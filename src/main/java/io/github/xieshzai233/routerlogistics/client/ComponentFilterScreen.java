package io.github.xieshzai233.routerlogistics.client;

import io.github.xieshzai233.routerlogistics.integration.ComponentFilterEdit;
import io.github.xieshzai233.routerlogistics.integration.ComponentFilterMenu;
import io.github.xieshzai233.routerlogistics.integration.ComponentRule;
import io.github.xieshzai233.routerlogistics.integration.ComponentSampleMatch;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.inventory.MenuAccess;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.network.PacketDistributor;

final class ComponentFilterScreen extends Screen implements MenuAccess<ComponentFilterMenu> {
    private static final String KEY = "gui.mr_more_modules.component_filter.";
    private static final int WIDTH = 206, MANUAL_HEIGHT = 208, SAMPLE_HEIGHT = 226;
    private static final int SLOT = 18, INV_X = 22, INV_Y = 114, ENTRIES_PER_PAGE = 4;
    private final ComponentFilterMenu menu;
    private final Inventory inventory;
    private final ComponentSamplePicker picker = new ComponentSamplePicker();
    private final List<Button> choiceButtons = new ArrayList<>();
    private ComponentRule draft;
    private Component error = Component.empty();
    private EditBox item, component, value;
    private Button mode, save, tab, sameItem, prev, next, nbtMode, durability, components;
    private boolean sampleMode, pending, stale;
    private int left, top, panelHeight, page;
    /** 0 = sample-field mode, 1 = manual mode, 2 = exact sample mode (Sophisticated-style). */
    private int editMode;
    private ComponentSampleMatch exact = ComponentSampleMatch.DEFAULT;
    private ItemStack exactSample = ItemStack.EMPTY;

    ComponentFilterScreen(ComponentFilterMenu menu, Inventory inventory, Component title) {
        super(title);
        this.menu = menu;
        this.inventory = inventory;
        exactSample = ComponentSampleMatch.sample(menu.getFilterStack());
        exact = ComponentSampleMatch.read(menu.getFilterStack());
        draft = ComponentRule.read(menu.getFilterStack());
        sampleMode = draft == null && exactSample.isEmpty();
        editMode = sampleMode ? 0 : exactSample.isEmpty() ? 1 : 2;
        if (draft == null) draft = new ComponentRule("", "minecraft:custom_data", ComponentRule.Mode.EXISTS, "");
    }

    @Override public ComponentFilterMenu getMenu() { return menu; }
    @Override public boolean isPauseScreen() { return false; }

    @Override protected void init() {
        if (item != null) capture();
        item = component = value = null;
        choiceButtons.clear();
        panelHeight = editMode == 1 ? MANUAL_HEIGHT : SAMPLE_HEIGHT;
        left = (width - WIDTH) / 2;
        top = (height - panelHeight) / 2;
        tab = button(10, 21, WIDTH - 20, 17, tabLabel(), b -> {
            if (item != null) capture();
            error = Component.empty();
            editMode = (editMode + 1) % 3;
            sampleMode = editMode == 0;
            rebuildWidgets();
        });
        if (editMode == 0) initSample();
        else if (editMode == 2) initExact();
        else initManual();
        button(10, panelHeight - 25, 88, 20, label("cancel"), b -> onClose());
        save = button(WIDTH - 98, panelHeight - 25, 88, 20, label("save"), b -> submit());
        refresh();
    }

    private void initManual() {
        item = field(53, "item", ComponentRule.ID_LIMIT, draft.item());
        component = field(84, "component", ComponentRule.ID_LIMIT, draft.component());
        mode = button(10, 108, WIDTH - 20, 20, modeLabel(), b -> {
            capture();
            var modes = ComponentRule.Mode.values();
            draft = new ComponentRule(draft.item(), draft.component(), modes[(draft.mode().ordinal() + 1) % modes.length], draft.value());
            b.setMessage(modeLabel());
            refresh();
        });
        value = field(142, "value", ComponentRule.VALUE_LIMIT, draft.value());
    }

    private void initSample() {
        sameItem = button(10, 81, 58, 17, sameItemLabel(), b -> {
            picker.sameItem = !picker.sameItem;
            b.setMessage(sameItemLabel());
        });
        sameItem.setTooltip(Tooltip.create(label("same_item_hint")));
        for (int i = 0; i < ENTRIES_PER_PAGE; i++) {
            int index = i;
            choiceButtons.add(button(72, 42 + i * 14, 124, 14, Component.empty(), b -> {
                var choice = choiceAt(index);
                if (choice != null) picker.toggle(choice);
                error = Component.empty();
                refresh();
            }));
        }
        prev = button(72, 99, 18, 14, Component.literal("‹"), b -> { page--; refresh(); });
        next = button(178, 99, 18, 14, Component.literal("›"), b -> { page++; refresh(); });
    }

    private Component tabLabel() {
        return label(switch (editMode) { case 0 -> "edit_manually"; case 1 -> "edit_exact"; default -> "edit_from_sample"; });
    }

    /** Sophisticated-Storage-style exact mode: pick a sample, toggle durability/components, choose AND/OR. */
    private void initExact() {
        durability = button(72, 42, 124, 14, exactLabel("match_durability", exact.matchDurability()), b -> {
            exact = new ComponentSampleMatch(!exact.matchDurability(), exact.matchComponents(), exact.nbtMode());
            b.setMessage(exactLabel("match_durability", exact.matchDurability()));
        });
        durability.setTooltip(Tooltip.create(label("match_durability_hint")));
        components = button(72, 56, 124, 14, exactLabel("match_components", exact.matchComponents()), b -> {
            exact = new ComponentSampleMatch(exact.matchDurability(), !exact.matchComponents(), exact.nbtMode());
            b.setMessage(exactLabel("match_components", exact.matchComponents()));
        });
        components.setTooltip(Tooltip.create(label("match_components_hint")));
        nbtMode = button(72, 70, 124, 14, Component.literal("")
                .append(label("nbt_mode")).append(": ")
                .append(label("nbt_mode." + exact.nbtMode().getSerializedName())), b -> {
            var modes = ComponentSampleMatch.NbtMode.values();
            exact = new ComponentSampleMatch(exact.matchDurability(), exact.matchComponents(),
                    modes[(exact.nbtMode().ordinal() + 1) % modes.length]);
            b.setMessage(Component.literal("").append(label("nbt_mode")).append(": ")
                    .append(label("nbt_mode." + exact.nbtMode().getSerializedName())));
        });
        nbtMode.setTooltip(Tooltip.create(label("nbt_mode_hint")));
    }

    private Component exactLabel(String key, boolean on) {
        return Component.literal("").append(label(key)).append(": ").append(label(on ? "on" : "off"));
    }

    private Button button(int x, int y, int w, int h, Component text, Button.OnPress press) {
        return addRenderableWidget(Button.builder(text, press).bounds(left + x, top + y, w, h).build());
    }

    private EditBox field(int y, String key, int max, String initial) {
        var box = new EditBox(font, left + 10, top + y, WIDTH - 20, 17, label(key));
        box.setMaxLength(max);
        box.setValue(initial);
        return addRenderableWidget(box);
    }

    private Component modeLabel() { return label("mode." + draft.mode().getSerializedName()); }
    private Component sameItemLabel() { return label(picker.sameItem ? "same_item" : "any_item"); }
    private static Component label(String suffix) { return Component.translatable(KEY + suffix); }

    private void capture() {
        draft = new ComponentRule(item.getValue(), component.getValue(), draft.mode(), value.getValue());
    }

    private ComponentSamplePicker.Choice choiceAt(int row) {
        int i = page * ENTRIES_PER_PAGE + row;
        return i >= 0 && i < picker.choices.size() ? picker.choices.get(i) : null;
    }

    private void refresh() {
        tab.active = !pending;
        if (sampleMode) {
            sameItem.active = !pending;
            for (int i = 0; i < choiceButtons.size(); i++) {
                Button b = choiceButtons.get(i);
                var choice = choiceAt(i);
                b.visible = choice != null;
                b.active = choice != null && !pending;
                if (choice != null) {
                    String prefix = (picker.isSelected(choice) ? "[✓] " : "[ ] ") + (choice.nbt() ? "NBT: " : "");
                    b.setMessage(Component.literal(font.plainSubstrByWidth(prefix + choice.id(), 116)));
                    var tooltip = (choice.nbt() ? label("nbt_field") : label("component")).copy()
                            .append(": ").append(shorten(choice.id())).append("\n");
                    b.setTooltip(Tooltip.create(choice.value() == null ? tooltip.append(label("mode.exists"))
                            : tooltip.append(shorten(choice.value().toString()))));
                }
            }
            prev.active = !pending && page > 0;
            next.active = !pending && (page + 1) * ENTRIES_PER_PAGE < picker.choices.size();
        } else {
            mode.active = !pending;
            item.setEditable(!pending);
            component.setEditable(!pending);
            boolean acceptsValue = draft.mode() != ComponentRule.Mode.EXISTS;
            value.setEditable(acceptsValue && !pending);
            value.setVisible(acceptsValue);
        }
        save.active = !pending && !stale
                && (editMode == 1 || (editMode == 0 ? picker.rule() != null : !exactSample.isEmpty()));
        if (editMode == 2) {
            durability.active = !pending;
            components.active = !pending;
            nbtMode.active = !pending;
        }
    }

    private static String shorten(String text) { return text.length() <= 160 ? text : text.substring(0, 157) + "..."; }

    private void submit() {
        if (pending || stale) return;
        if (editMode == 2) {
            // Exact mode: the sample is re-sent so the server copy matches what the player sees.
            pending = true;
            error = Component.empty();
            refresh();
            PacketDistributor.sendToServer(new ComponentFilterEdit.SetSample(menu.containerId, exactCell()));
            PacketDistributor.sendToServer(new ComponentFilterEdit.SetMatch(menu.containerId, exact));
            return;
        }
        ComponentRule requested;
        if (sampleMode) {
            requested = picker.rule();
            if (requested == null) return;
        } else {
            capture();
            requested = draft;
        }
        if (requested.item().length() > ComponentRule.ID_LIMIT || requested.component().length() > ComponentRule.ID_LIMIT
                || requested.value().length() > ComponentRule.VALUE_LIMIT) {
            error = label("error.length");
            return;
        }
        pending = true;
        error = Component.empty();
        refresh();
        PacketDistributor.sendToServer(new ComponentFilterEdit(menu.containerId, requested));
    }

    /** Inventory cell holding the sample the player picked; the server validates and copies it. */
    private int exactCell() {
        if (exactSample.isEmpty()) return -1;
        for (int cell = 0; cell < 36; cell++) {
            if (ItemStack.isSameItemSameComponents(stackAt(cell), exactSample)) return cell;
        }
        return -1;
    }

    static void receive(ComponentFilterEdit.Reply reply) {
        if (Minecraft.getInstance().screen instanceof ComponentFilterScreen screen
                && screen.menu.containerId == reply.menuId() && screen.pending) {
            screen.pending = false;
            if (reply.result() == ComponentFilterEdit.Result.SAVED) screen.onClose();
            else {
                screen.error = label("error." + reply.result().key());
                screen.stale = reply.result() == ComponentFilterEdit.Result.STALE;
                screen.refresh();
            }
        }
    }

    @Override public boolean mouseClicked(double x, double y, int button) {
        if (!pending && button == 0 && (sampleMode || editMode == 2)) {
            int row = inventoryCell(x, y);
            if (row >= 0 || over(x, y, 11, 56, SLOT, SLOT)) {
                var stack = row >= 0 ? stackAt(row) : ItemStack.EMPTY;
                if (editMode == 2) {
                    exactSample = stack.copyWithCount(1);
                    error = Component.empty();
                    refresh();
                } else {
                    picker.setSample(stack, inventory.player.registryAccess());
                    page = 0;
                    error = Component.empty();
                    refresh();
                }
                return true;
            }
        }
        return super.mouseClicked(x, y, button);
    }

    private int inventoryCell(double x, double y) {
        if (!over(x, y, INV_X, INV_Y, 9 * SLOT, 4 * SLOT)) return -1;
        return (int) (x - left - INV_X) / SLOT + 9 * ((int) (y - top - INV_Y) / SLOT);
    }

    private ItemStack stackAt(int cell) { return inventory.getItem((cell + 9) % 36); }

    private boolean over(double mx, double my, int x, int y, int w, int h) {
        return mx >= left + x && mx < left + x + w && my >= top + y && my < top + y + h;
    }

    @Override public void renderBackground(GuiGraphics g, int x, int y, float partial) {
        // World blur runs once, before the panel and Screen's widgets.
        super.renderBackground(g, x, y, partial);
        g.fill(left, top, left + WIDTH, top + panelHeight, 0xff242221);
        g.fill(left + 1, top + 1, left + WIDTH - 1, top + panelHeight - 1, 0xffe4ddcf);
        g.fill(left + 2, top + 2, left + WIDTH - 2, top + 18, 0xff514637);
        g.drawCenteredString(font, title, left + WIDTH / 2, top + 6, 0xfff5ebd9);
        if (sampleMode || editMode == 2) {
            drawText(g, "sample", 11, 45);
            slot(g, 11, 56, editMode == 2 ? exactSample : picker.sample);
            if (editMode == 2) {
                if (exactSample.isEmpty()) g.drawWordWrap(font, label("pick_exact_sample"), left + 74, top + 47, 117, 0xff312a22);
                drawText(g, "settings", 72, 34);
            } else if (picker.choices.isEmpty()) g.drawWordWrap(font, label(picker.sample.isEmpty() ? "pick_sample" : "no_sample_data"),
                    left + 74, top + 47, 117, 0xff312a22);
            for (int cell = 0; cell < 36; cell++) {
                slot(g, INV_X + cell % 9 * SLOT, INV_Y + cell / 9 * SLOT, stackAt(cell));
            }
            if (editMode == 0 && !picker.choices.isEmpty()) {
                int pages = (picker.choices.size() + ENTRIES_PER_PAGE - 1) / ENTRIES_PER_PAGE;
                g.drawCenteredString(font, Component.literal((page + 1) + " / " + pages), left + 134, top + 102, 0xff312a22);
            }
        } else {
            drawText(g, "item", 10, 43);
            drawText(g, "component", 10, 74);
            if (draft.mode() != ComponentRule.Mode.EXISTS) drawText(g, "value", 10, 132);
        }
        g.drawWordWrap(font, error, left + 10, top + panelHeight - (editMode == 1 ? 43 : 38), WIDTH - 20, 0xff912b29);
    }

    private void drawText(GuiGraphics g, String key, int x, int y) {
        g.drawString(font, label(key), left + x, top + y, 0xff312a22, false);
    }

    private void slot(GuiGraphics g, int dx, int dy, ItemStack stack) {
        int x = left + dx, y = top + dy;
        g.fill(x, y, x + SLOT, y + SLOT, 0xff514637);
        g.fill(x + 1, y + 1, x + SLOT, y + SLOT, 0xffa99b84);
        if (!stack.isEmpty()) g.renderItem(stack, x + 1, y + 1);
    }

    @Override public void render(GuiGraphics g, int x, int y, float partial) {
        super.render(g, x, y, partial);
        if (sampleMode || editMode == 2) {
            int cell = inventoryCell(x, y);
            ItemStack stack = cell >= 0 ? stackAt(cell)
                    : over(x, y, 11, 56, SLOT, SLOT) ? (editMode == 2 ? exactSample : picker.sample) : ItemStack.EMPTY;
            if (!stack.isEmpty()) g.renderTooltip(font, stack, x, y);
        }
    }

    @Override public void onClose() {
        if (pending) return;
        if (minecraft != null && minecraft.player != null) {
            if (menu.getLocator().filterSlot() >= 0 && !stale) PacketDistributor.sendToServer(new ComponentFilterEdit.Close(menu.containerId));
            else minecraft.player.closeContainer();
        } else super.onClose();
    }
}
