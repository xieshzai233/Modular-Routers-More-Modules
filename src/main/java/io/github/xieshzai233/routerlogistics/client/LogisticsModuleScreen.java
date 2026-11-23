package io.github.xieshzai233.routerlogistics.client;

import java.util.ArrayList;
import java.util.List;

import org.apache.commons.lang3.Range;
import org.lwjgl.glfw.GLFW;

import io.github.xieshzai233.routerlogistics.integration.FluidModule3;
import io.github.xieshzai233.routerlogistics.integration.JournalPayload;
import io.github.xieshzai233.routerlogistics.integration.LogisticsModule;
import io.github.xieshzai233.routerlogistics.integration.SettingsPayload;
import io.github.xieshzai233.routerlogistics.integration.SettingsStore;
import io.github.xieshzai233.routerlogistics.logic.SettingSpec;
import io.github.xieshzai233.routerlogistics.logic.PendingEdit;
import me.desht.modularrouters.client.ModularRoutersClient;
import me.desht.modularrouters.client.gui.module.ModuleScreen;
import me.desht.modularrouters.client.util.ClientUtil;
import me.desht.modularrouters.client.gui.widgets.textfield.IntegerTextField;
import me.desht.modularrouters.container.ModuleMenu;
import me.desht.modularrouters.core.ModDataComponents;
import me.desht.modularrouters.logic.compiled.CompiledFluidModule;
import me.desht.modularrouters.logic.settings.TransferDirection;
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

    private record TargetPage(int number, ModuleTarget target) {
        String key() { return LogisticsModule.targetKey(target); }
        String face() { return target.face == null ? "–" : target.face.getName(); }
        Component details() {
            var pos = target.gPos.pos();
            return Component.translatable("gui.routerlogistics.target_details", number, pos.getX(), pos.getY(), pos.getZ(),
                    face(), target.gPos.dimension().location().toString());
        }
    }

    private record Row(int page, int y, SettingSpec.Field field, TargetPage target) {
        String targetKey() { return target == null ? null : target.key(); }
    }

    private CompoundTag draft = new CompoundTag();
    private CompoundTag pendingChanges = new CompoundTag();
    private CompoundTag expectedChanges = new CompoundTag();
    private boolean draftInitialized;
    private SettingSpec.Profile profile;
    private boolean directional;
    private final List<Row> rows = new ArrayList<>();
    private final List<AbstractWidget> widgets = new ArrayList<>();
    private ChoiceButton pager;
    private final List<ChoiceButton> journalButtons = new ArrayList<>();
    private CompoundTag journal = new CompoundTag();
    private int journalPage = -1;
    private int pageCount = 1;
    private int page;
    private final PendingEdit pendingEdit = new PendingEdit();

    public LogisticsModuleScreen(ModuleMenu menu, Inventory inventory, Component title) {
        super(menu, inventory, title);
    }

    @Override
    public void init() {
        super.init();
        if (!draftInitialized) {
            draft = SettingsStore.config(moduleItemStack).copy();
            pendingChanges = new CompoundTag();
            directional = moduleItemStack.getItem() instanceof FluidModule3;
            if (directional) {
                var settings = moduleItemStack.getOrDefault(ModDataComponents.FLUID_SETTINGS.get(),
                        CompiledFluidModule.FluidModuleSettings.DEFAULT);
                draft.putInt(DIRECTION, SettingSpec.fluidDirectionChoice(
                        settings.direction() == TransferDirection.FROM_ROUTER));
            }
            draftInitialized = true;
        }
        profile = SettingsStore.profile(moduleItemStack.getItem());
        widgets.clear();
        journalButtons.clear();
        pager = null;
        rebuildPages();
    }

    private void rebuildPages() {
        for (var widget : widgets) removeWidget(widget);
        for (var button : journalButtons) removeWidget(button);
        journalButtons.clear();
        if (pager != null) removeWidget(pager);
        widgets.clear();
        rows.clear();
        pager = null;
        if (profile == null) return;
        planPages();
        page = Math.min(page, pageCount - 1);
        buildWidgets();
        if (journalPage >= 0) buildJournal();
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
            rows.add(new Row(page, ROW_Y[row], null, null));
            if (++row == ROW_Y.length) { row = 0; page++; }
        }
        boolean pull = draft.getBoolean("pull");
        for (SettingSpec.Field field : SettingSpec.visibleGlobal(profile, pull)) {
            rows.add(new Row(page, ROW_Y[row], field, null));
            if (++row == ROW_Y.length) { row = 0; page++; }
        }
        if (row != 0) { row = 0; page++; }
        List<SettingSpec.Field> targetFields = SettingSpec.visibleTargets(profile, pull);
        if (!targetFields.isEmpty()) {
            int index = 0;
            for (ModuleTarget target : LogisticsModule.orderedTargets(ITargetedModule.getTargets(moduleItemStack, false))) {
                var info = new TargetPage(++index, target);
                for (SettingSpec.Field field : targetFields) {
                    rows.add(new Row(page, ROW_Y[row], field, info));
                    if (++row == ROW_Y.length) { row = 0; page++; }
                }
                if (row != 0) { row = 0; page++; }
            }
        }
        pageCount = Math.max(1, page + (row != 0 ? 1 : 0));
        journalPage = profile == SettingSpec.Profile.TIMER ? -1 : pageCount++;
    }

    private static net.minecraft.network.chat.MutableComponent journalText(String key, Object... args) {
        return Component.translatable("gui.routerlogistics.journal." + key, args);
    }

    private void buildJournal() {
        journalButton(18, "pending", JournalPayload.NEXT_PENDING);
        journalButton(38, "history", JournalPayload.NEXT_ARCHIVED);
        journalButton(58, "archive", JournalPayload.ACKNOWLEDGE);
        updateJournalTooltips();
    }

    private void journalButton(int y, String label, int action) {
        var button = new ChoiceButton(leftPos + LABEL_X, topPos + y, 60, BUTTON_H, journalText(label),
                Tooltip.create(journalText(label + "_hint")), () -> {
                    flushSettings();
                    PacketDistributor.sendToServer(new JournalPayload(menu.containerId, action));
                });
        if (action == JournalPayload.ACKNOWLEDGE) {
            button.setDynamicLabel(() -> journalText(journal.getString("status").equals("confirm") ? "confirm_button" : label));
        }
        journalButtons.add(addRenderableWidget(button));
    }

    public void acceptJournal(CompoundTag reply) {
        if (reply.getInt("window") != menu.containerId) return;
        journal = reply.copy();
        updateJournalTooltips();
    }

    private void updateJournalTooltips() {
        if (journalButtons.size() != 3) return;
        var details = journalText("counts", journal.getInt("pending"), journal.getInt("archived"));
        var entry = journal.getCompound("entry");
        if (!entry.isEmpty()) {
            var sample = entry.getCompound("sample");
            details.append("\n").append(journalText("batch", entry.getString("stage"), entry.getLong("amount"), sample.getString("id"), entry.getLong("tick")));
            String remote = entry.getString("target");
            if (remote.isEmpty()) remote = entry.getString("candidate_targets");
            details.append("\n").append(journalText("target", entry.getString("direction"), remote.isEmpty() ? "–" : readableTargets(remote)));
            var origin = entry.getCompound("router");
            if (!origin.isEmpty()) {
                details.append("\n").append(journalText("origin", origin.getString("dimension"),
                        java.util.Arrays.toString(origin.getIntArray("pos")), origin.getString("buffer_item"), origin.getInt("buffer_count")));
                if (origin.contains("buffer_fingerprint")) details.append("\n").append(journalText("buffer_fingerprint", origin.getString("buffer_fingerprint")));
            } else details.append("\n").append(journalText("legacy_origin"));
            for (String key : List.of("request", "observed_drain")) {
                var stack = entry.getCompound(key);
                if (!stack.isEmpty()) details.append("\n").append(journalText(key, stack.getLong("amount"), stack.getString("id")));
            }
            if (entry.contains("delivered")) details.append("\n").append(journalText("confirmed",
                    entry.getLong("delivered"), entry.getLong("refunded")));
        }
        journalButtons.get(0).setTooltip(Tooltip.create(journalText("pending_hint").append("\n").append(details)));
        journalButtons.get(1).setTooltip(Tooltip.create(journalText("history_hint").append("\n").append(details)));
    }

    private static String readableTargets(String keys) {
        var targets = new ArrayList<String>();
        for (String key : keys.split(", ")) {
            int last = key.lastIndexOf('/');
            int second = last < 0 ? -1 : key.lastIndexOf('/', last - 1);
            try {
                if (second < 0) { targets.add(key); continue; }
                var pos = net.minecraft.core.BlockPos.of(Long.parseLong(key.substring(second + 1, last)));
                targets.add(key.substring(0, second) + " [" + pos.getX() + ", " + pos.getY() + ", " + pos.getZ() + "] " + key.substring(last + 1));
            } catch (NumberFormatException badLegacyKey) {
                targets.add(key);
            }
        }
        return String.join(", ", targets);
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
                            if (!pendingChanges.contains(DIRECTION)) expectedChanges.putInt(DIRECTION, draft.getInt(DIRECTION));
                            draft.putInt(DIRECTION, next);
                            pendingChanges.putInt(DIRECTION, next);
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
                field.setValue(SettingsStore.read(tag, row.field()));
                var hint = Component.translatable("gui.routerlogistics.hint." + row.field().key());
                if (row.target() != null) hint.append("\n").append(row.target().details());
                field.setTooltip(Tooltip.create(hint));
                field.setResponder(text -> {
                    int value = text.isEmpty() ? 0 : Integer.parseInt(text);
                    write(row, value);
                    schedule();
                });
                addRenderableWidget(field);
                widgets.add(field);
            } else {
                var button = new ChoiceButton(leftPos + WIDGET_X, topPos + row.y(), WIDGET_W, BUTTON_H,
                        label(row.field(), SettingsStore.read(tag, row.field())),
                        Tooltip.create(Component.translatable("gui.routerlogistics.hint." + row.field().key())),
                        () -> {
                            int current = SettingsStore.read(rowTag(row), row.field());
                            int next = current + 1 > row.field().max() ? row.field().min() : current + 1;
                            write(row, next);
                            schedule();
                            if (row.field().key().equals("pull") && !SettingSpec.target(profile).isEmpty()) {
                                page = 0;
                                rebuildPages();
                            }
                        });
                button.setDynamicLabel(() -> label(row.field(), SettingsStore.read(rowTag(row), row.field())));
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
            if (!pendingChanges.contains(row.field().key())) expectedChanges.putInt(row.field().key(), SettingsStore.read(draft, row.field()));
            SettingsStore.write(draft, row.field(), value);
            SettingsStore.write(pendingChanges, row.field(), value);
            return;
        }
        CompoundTag target = SettingsStore.targetTag(draft, row.targetKey());
        CompoundTag changedTarget = SettingsStore.targetTag(pendingChanges, row.targetKey());
        if (!changedTarget.contains(row.field().key())) {
            var expected = SettingsStore.targetTag(expectedChanges, row.targetKey());
            expected.putInt(row.field().key(), SettingsStore.read(target, row.field()));
            SettingsStore.storeTargetTag(expectedChanges, row.targetKey(), expected);
        }
        SettingsStore.write(target, row.field(), value);
        SettingsStore.storeTargetTag(draft, row.targetKey(), target);
        SettingsStore.write(changedTarget, row.field(), value);
        SettingsStore.storeTargetTag(pendingChanges, row.targetKey(), changedTarget);
    }

    private void schedule() {
        pendingEdit.edited();
    }

    private void send() {
        if (profile == null || pendingChanges.isEmpty()) return;
        var changes = pendingChanges.copy();
        changes.put("expected", expectedChanges);
        expectedChanges = new CompoundTag();
        pendingChanges = new CompoundTag();
        PacketDistributor.sendToServer(new SettingsPayload(menu.getLocator(), changes));
    }

    @Override
    public void containerTick() {
        super.containerTick();
        pendingEdit.tick(this::send);
    }

    private void flushSettings() {
        pendingEdit.flush(this::send);
    }

    @Override public boolean mouseClicked(double x, double y, int button) {
        // The parent handles Back and smart-filter navigation inside this dispatch.
        flushSettings();
        return super.mouseClicked(x, y, button);
    }

    @Override public boolean keyPressed(int key, int scanCode, int modifiers) {
        if (key == GLFW.GLFW_KEY_ESCAPE || key == GLFW.GLFW_KEY_ENTER || key == GLFW.GLFW_KEY_KP_ENTER
                || key == GLFW.GLFW_KEY_SPACE || ClientUtil.isInvKey(key)
                || ModularRoutersClient.keybindConfigure.getKey().getValue() == key) flushSettings();
        return super.keyPressed(key, scanCode, modifiers);
    }

    @Override public void onClose() {
        flushSettings();
        super.onClose();
    }

    @Override public void removed() {
        flushSettings();
        super.removed();
    }

    private void applyPage() {
        for (int index = 0; index < rows.size(); index++) {
            widgets.get(index).visible = rows.get(index).page() == page;
        }
        for (var button : journalButtons) button.visible = page == journalPage;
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
        if (page == journalPage) {
            String status = journal.getString("status");
            Component title = status.equals("viewing") ? journalText("entry", journal.getInt("index"),
                    journal.getInt(journal.getBoolean("history") ? "archived" : "pending"))
                    : journalText(status.isEmpty() ? "title" : status);
            graphics.drawString(font, title, LABEL_X, 8, 0x404040, false);
            return;
        }
        for (Row row : rows) {
            if (row.page() != page) continue;
            String key = row.field() == null ? DIRECTION : row.field().key();
            graphics.drawString(font, Component.translatable("gui.routerlogistics.field." + key), LABEL_X, row.y() + 3, 0x404040, false);
        }
        var info = pageTarget();
        if (info == null) return;
        var pos = info.target().gPos.pos();
        graphics.drawString(font, "#" + info.number() + " · " + info.face(), LABEL_X, 8, 0x404040, false);
        graphics.drawString(font, "X " + pos.getX(), LABEL_X, 36, 0x404040, false);
        graphics.drawString(font, "Y " + pos.getY(), LABEL_X, 48, 0x404040, false);
        graphics.drawString(font, "Z " + pos.getZ(), LABEL_X, 60, 0x404040, false);
    }

    private TargetPage pageTarget() {
        for (Row row : rows) {
            if (row.page() == page && row.target() != null) return row.target();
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
