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
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.Inventory;
import net.neoforged.neoforge.network.PacketDistributor;

/**
 * Stock module screen with the Router Logistics settings in its right-hand column.
 * Numeric rows use MR's text field on a painted dark plate; choices cycle through the same plate.
 */
public class LogisticsModuleScreen extends ModuleScreen {
    private static final int[] ROW_Y = {18, 38, 58};
    private static final int LABEL_X = 128;
    private static final int WIDGET_X = 150;
    private static final int WIDGET_W = 36;
    private static final int FIELD_H = 12;
    private static final int BUTTON_H = 14;
    private static final int PAGER_X = 128;
    private static final int PAGER_Y = 82;
    private static final int PAGER_W = 30;
    private static final String DIRECTION = "direction";

    private record Row(int page, int y, SettingSpec.Field field, String targetKey) {}

    private CompoundTag draft = new CompoundTag();
    private SettingSpec.Profile profile;
    private boolean directional;
    private final List<Row> rows = new ArrayList<>();
    private final List<AbstractWidget> widgets = new ArrayList<>();
    private ChoiceButton pager;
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
        directional = moduleItemStack.getItem() instanceof io.github.xieshzai233.routerlogistics.integration.FluidModule3;
        rows.clear();
        widgets.clear();
        pageCount = 1;
        page = 0;
        if (profile == null) return;
        planPages();
        buildWidgets();
        if (pageCount > 1) {
            pager = new ChoiceButton(leftPos + PAGER_X, topPos + PAGER_Y, PAGER_W, BUTTON_H, pagerLabel(),
                    Tooltip.create(Component.translatable("gui.routerlogistics.page")),
                    () -> { page = (page + 1) % pageCount; applyPage(); });
            addRenderableWidget(pager);
        }
        applyPage();
    }

    private void planPages() {
        int page = 0;
        int row = 0;
        if (directional) {
            rows.add(new Row(page, ROW_Y[row], null, DIRECTION));
            if (++row == ROW_Y.length) { row = 0; page++; }
        }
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

    private void buildWidgets() {
        for (Row row : rows) {
            if (row.field() == null) {
                int value = draft.getInt(DIRECTION);
                var button = new ChoiceButton(leftPos + WIDGET_X, topPos + row.y(), WIDGET_W, BUTTON_H,
                        Component.translatable("gui.routerlogistics.direction." + value),
                        Tooltip.create(Component.translatable("gui.routerlogistics.hint.direction")),
                        () -> {
                            int next = draft.getInt(DIRECTION) == 0 ? 1 : 0;
                            draft.putInt(DIRECTION, next);
                            schedule();
                        });
                button.setDynamicLabel(() -> Component.translatable("gui.routerlogistics.direction." + draft.getInt(DIRECTION)));
                addRenderableWidget(button);
                widgets.add(button);
                continue;
            }
            CompoundTag tag = row.targetKey() == null ? draft : SettingsStore.targetTag(draft, row.targetKey());
            if (row.field().type() == SettingSpec.Type.INT) {
                IntegerTextField field = new IntegerTextField(font, leftPos + WIDGET_X, topPos + row.y(), WIDGET_W, FIELD_H,
                        Range.of(row.field().min(), row.field().max()));
                field.setValue(SettingsStore.read(tag, row.field().key(), SettingSpec.defaultValue(row.field())));
                field.setTooltip(Tooltip.create(Component.translatable("gui.routerlogistics.hint." + row.field().key())));
                field.setResponder(text -> {
                    int value = text.isEmpty() ? 0 : Integer.parseInt(text);
                    write(row, value);
                    schedule();
                });
                addRenderableWidget(field);
                widgets.add(field);
            } else {
                var button = new ChoiceButton(leftPos + WIDGET_X, topPos + row.y(), WIDGET_W, BUTTON_H,
                        label(row.field(), SettingsStore.read(tag, row.field().key(), SettingSpec.defaultValue(row.field()))),
                        Tooltip.create(Component.translatable("gui.routerlogistics.hint." + row.field().key())),
                        () -> {
                            int current = SettingsStore.read(rowTag(row), row.field().key(), SettingSpec.defaultValue(row.field()));
                            int next = current + 1 > row.field().max() ? row.field().min() : current + 1;
                            write(row, next);
                            schedule();
                        });
                button.setDynamicLabel(() -> label(row.field(), SettingsStore.read(rowTag(row), row.field().key(), SettingSpec.defaultValue(row.field()))));
                addRenderableWidget(button);
                widgets.add(button);
            }
        }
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
        if (pager != null) pager.setLabel(pagerLabel());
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
    protected void renderBg(GuiGraphics graphics, float partialTick, int mouseX, int mouseY) {
        super.renderBg(graphics, partialTick, mouseX, mouseY);
        for (int index = 0; index < rows.size(); index++) {
            Row row = rows.get(index);
            if (row.page() != page) continue;
            int x = leftPos + WIDGET_X;
            int y = topPos + row.y();
            int height = row.field() != null && row.field().type() == SettingSpec.Type.INT ? FIELD_H : BUTTON_H;
            graphics.fill(x - 1, y - 1, x + WIDGET_W - 1, y + height, 0xFF4A4A4A);
            graphics.fill(x, y, x + WIDGET_W - 2, y + height - 1, 0xFF101010);
        }
    }

    @Override
    protected void renderLabels(GuiGraphics graphics, int mouseX, int mouseY) {
        super.renderLabels(graphics, mouseX, mouseY);
        for (Row row : rows) {
            if (row.page() != page) continue;
            String key = row.field() == null ? DIRECTION : row.field().key();
            graphics.drawString(font, Component.translatable("gui.routerlogistics.field." + key), LABEL_X, row.y() + 3, 0x404040, false);
        }
        String header = pageTarget();
        if (header != null) graphics.drawString(font, header, LABEL_X, 8, 0x404040, false);
    }

    private String pageTarget() {
        for (Row row : rows) {
            if (row.page() != page || row.targetKey() == null) continue;
            int split = row.targetKey().indexOf('/');
            String dimension = split < 0 ? row.targetKey() : row.targetKey().substring(0, split);
            return "目标 " + (rows.indexOf(row) + 1) + " · " + dimension;
        }
        return null;
    }

    /** Small dark plate with centred text, used for every non-numeric setting. */
    private static final class ChoiceButton extends AbstractWidget {
        private final Tooltip tooltip;
        private final Runnable action;
        private Component label;
        private java.util.function.Supplier<Component> dynamic;

        ChoiceButton(int x, int y, int width, int height, Component label, Tooltip tooltip, Runnable action) {
            super(x, y, width, height, label);
            this.label = label;
            this.tooltip = tooltip;
            this.action = action;
            setTooltip(tooltip);
        }

        void setDynamicLabel(java.util.function.Supplier<Component> dynamic) {
            this.dynamic = dynamic;
        }

        void setLabel(Component label) {
            this.label = label;
        }

        @Override protected void updateWidgetNarration(net.minecraft.client.gui.narration.NarrationElementOutput output) {
            defaultButtonNarrationText(output);
        }

        @Override public void onClick(double mouseX, double mouseY) {
            action.run();
        }

        @Override protected void renderWidget(GuiGraphics graphics, int mouseX, int mouseY, float partialTick) {
            Component text = dynamic == null ? label : dynamic.get();
            graphics.fill(getX() - 1, getY() - 1, getX() + width - 1, getY() + height, 0xFF4A4A4A);
            graphics.fill(getX(), getY(), getX() + width - 2, getY() + height - 1, 0xFF101010);
            int color = isHovered() ? 0xFFFFE08A : 0xFFE0E0E0;
            graphics.drawCenteredString(net.minecraft.client.Minecraft.getInstance().font, text,
                    getX() + (width - 2) / 2, getY() + (height - 8) / 2, color);
        }
    }
}
