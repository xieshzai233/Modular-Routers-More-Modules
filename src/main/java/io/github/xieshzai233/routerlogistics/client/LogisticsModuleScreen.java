package io.github.xieshzai233.routerlogistics.client;

import java.util.ArrayList;
import java.util.List;

import org.apache.commons.lang3.Range;

import io.github.xieshzai233.routerlogistics.integration.LogisticsModule;
import io.github.xieshzai233.routerlogistics.integration.SettingsPayload;
import io.github.xieshzai233.routerlogistics.integration.SettingsStore;
import io.github.xieshzai233.routerlogistics.logic.SettingSpec;
import me.desht.modularrouters.client.gui.module.ModuleScreen;
import me.desht.modularrouters.client.gui.widgets.textfield.IntegerTextField;
import me.desht.modularrouters.container.ModuleMenu;
import me.desht.modularrouters.item.module.ITargetedModule;
import me.desht.modularrouters.logic.ModuleTarget;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.AbstractWidget;
import net.minecraft.client.gui.components.Button;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.Inventory;
import net.neoforged.neoforge.network.PacketDistributor;

/**
 * The stock module screen with the Router Logistics settings added in its spare column.
 * Values live in a local draft and are pushed through {@link SettingsPayload}; paging keeps
 * per-target lists inside the unchanged window.
 */
public class LogisticsModuleScreen extends ModuleScreen {
    private static final int[] ROW_Y = {18, 40, 62};
    private static final int LABEL_X = 130;
    private static final int WIDGET_X = 152;
    private static final int WIDGET_W = 34;
    private static final int WIDGET_H = 14;
    private static final int PAGER_X = 130;
    private static final int PAGER_Y = 86;
    private static final int PAGER_W = 38;

    private record Row(int page, int y, SettingSpec.Field field, String targetKey) {}

    private CompoundTag draft = new CompoundTag();
    private SettingSpec.Profile profile;
    private final List<Row> rows = new ArrayList<>();
    private final List<AbstractWidget> widgets = new ArrayList<>();
    private Button pager;
    private int pageCount = 1;
    private int page;
    private int sendDelay;

    public LogisticsModuleScreen(ModuleMenu menu, Inventory inventory, Component title) {
        super(menu, inventory, title);
    }

    @Override
    public void init() {
        super.init();
        draft = SettingsStore.config(moduleItemStack).copy();
        profile = SettingsStore.profile(moduleItemStack.getItem());
        rows.clear();
        widgets.clear();
        if (profile == null) return;
        planPages();

        for (Row row : rows) {
            CompoundTag tag = row.targetKey() == null ? draft : SettingsStore.targetTag(draft, row.targetKey());
            if (row.field().type() == SettingSpec.Type.INT) {
                IntegerTextField field = new IntegerTextField(font, leftPos + WIDGET_X, topPos + row.y(),
                        WIDGET_W, 12, Range.of(row.field().min(), row.field().max()));
                field.setValue(SettingsStore.read(tag, row.field().key(), row.field().min()));
                field.useGuiTextBackground();
                field.setResponder(text -> {
                    int value = text.isEmpty() ? 0 : Integer.parseInt(text);
                    write(row, value);
                    schedule();
                });
                addRenderableWidget(field);
                widgets.add(field);
            } else {
                int selected = SettingsStore.read(tag, row.field().key(), 0);
                Button button = Button.builder(label(row.field(), selected), b -> {
                    int current = SettingsStore.read(rowTag(row), row.field().key(), 0);
                    int next = current + 1;
                    if (next > row.field().max()) next = row.field().min();
                    write(row, next);
                    b.setMessage(label(row.field(), next));
                    schedule();
                }).bounds(leftPos + WIDGET_X, topPos + row.y(), WIDGET_W, WIDGET_H).build();
                addRenderableWidget(button);
                widgets.add(button);
            }
        }

        if (pageCount > 1) {
            pager = Button.builder(pagerLabel(), b -> {
                page = (page + 1) % pageCount;
                applyPage();
            }).bounds(leftPos + PAGER_X, topPos + PAGER_Y, PAGER_W, WIDGET_H).build();
            addRenderableWidget(pager);
        }
        applyPage();
    }

    private void planPages() {
        int page = 0;
        int row = 0;
        for (SettingSpec.Field field : SettingSpec.global(profile)) {
            rows.add(new Row(page, ROW_Y[row], field, null));
            if (++row == ROW_Y.length) { row = 0; page++; }
        }
        if (row != 0) { row = 0; page++; }
        List<SettingSpec.Field> targetFields = SettingSpec.target(profile);
        if (!targetFields.isEmpty()) {
            for (ModuleTarget target : ITargetedModule.getTargets(moduleItemStack, false)) {
                String key = LogisticsModule.targetKey(target);
                for (SettingSpec.Field field : targetFields) {
                    rows.add(new Row(page, ROW_Y[row], field, key));
                    if (++row == ROW_Y.length) { row = 0; page++; }
                }
                if (row != 0) { row = 0; page++; }
            }
        }
        pageCount = Math.max(1, page + (row != 0 ? 1 : 0));
    }

    private CompoundTag rowTag(Row row) {
        return row.targetKey() == null ? draft : SettingsStore.targetTag(draft, row.targetKey());
    }

    private void write(Row row, int value) {
        if (row.targetKey() == null) {
            SettingsStore.write(draft, row.field(), value);
            return;
        }
        CompoundTag target = SettingsStore.targetTag(draft, row.targetKey());
        SettingsStore.write(target, row.field(), value);
        SettingsStore.storeTargetTag(draft, row.targetKey(), target);
    }

    private void schedule() {
        sendDelay = 4;
    }

    private void send() {
        if (profile == null) return;
        PacketDistributor.sendToServer(new SettingsPayload(menu.getLocator(), draft.copy()));
    }

    @Override
    public void containerTick() {
        super.containerTick();
        if (sendDelay > 0 && --sendDelay == 0) send();
    }

    @Override
    public void removed() {
        if (sendDelay > 0) send();
        sendDelay = 0;
        super.removed();
    }

    private void applyPage() {
        for (int index = 0; index < rows.size(); index++) {
            widgets.get(index).visible = rows.get(index).page() == page;
        }
        if (pager != null) pager.setMessage(pagerLabel());
    }

    private Component pagerLabel() {
        return Component.literal((page + 1) + "/" + pageCount);
    }

    private Component label(SettingSpec.Field field, int value) {
        if (field.type() == SettingSpec.Type.BOOL) {
            return Component.translatable(value == 0 ? "gui.routerlogistics.off" : "gui.routerlogistics.on");
        }
        if (field.type() == SettingSpec.Type.CHOICE) {
            return Component.translatable("gui.routerlogistics.choice." + field.key() + "." + value);
        }
        return Component.literal(Integer.toString(value));
    }

    @Override
    protected void renderLabels(GuiGraphics graphics, int mouseX, int mouseY) {
        super.renderLabels(graphics, mouseX, mouseY);
        for (int index = 0; index < rows.size(); index++) {
            Row row = rows.get(index);
            if (row.page() != page) continue;
            Component name = Component.translatable("gui.routerlogistics.field." + row.field().key());
            graphics.drawString(font, name, LABEL_X, row.y() + 3, 0x404040, false);
        }
    }

    @Override
    public void render(GuiGraphics graphics, int mouseX, int mouseY, float partialTick) {
        super.render(graphics, mouseX, mouseY, partialTick);
        if (pager != null && pager.isMouseOver(mouseX, mouseY)) {
            graphics.renderTooltip(font, Component.translatable("gui.routerlogistics.page"), mouseX, mouseY);
        }
    }
}
