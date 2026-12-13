package io.github.xieshzai233.routerlogistics.client;

import io.github.xieshzai233.routerlogistics.integration.ComponentFilterEdit;
import io.github.xieshzai233.routerlogistics.integration.ComponentFilterMenu;
import io.github.xieshzai233.routerlogistics.integration.ComponentRule;
import io.github.xieshzai233.routerlogistics.integration.ComponentSampleMatch;
import io.github.xieshzai233.routerlogistics.integration.InventorySlotOrder;
import me.desht.modularrouters.client.util.TintColor;
import net.neoforged.neoforge.client.gui.widget.ExtendedButton;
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
    private static final int WIDTH = RouterPanel.WIDTH, PANEL_HEIGHT = 222;
    private static final int SLOT = InventorySlotOrder.SLOT, INV_X = 7, INV_Y = 114, ENTRIES_PER_PAGE = 3;
    private static final int SAMPLE_X = 22, SAMPLE_Y = 53, HOTBAR_GAP = InventorySlotOrder.HOTBAR_GAP;
    private final ComponentFilterMenu menu;
    private final Inventory inventory;
    private final ComponentSamplePicker picker = new ComponentSamplePicker();
    private final List<Button> choiceButtons = new ArrayList<>();
    private ComponentRule draft;
    private Component error = Component.empty();
    private EditBox item, component, value;
    private final Button[] tabs = new Button[3];
    private Button mode, save, sameItem, prev, next, nbtMode, durability, components;
    private boolean pending, stale, sampleDirty;
    private int left, top, page;
    /** 0 = sample-field mode, 1 = manual mode, 2 = exact sample mode (Sophisticated-style). */
    private int editMode;
    /** Real player-inventory index of the picked exact sample; -1 means cleared. */
    private int selectedExactSlot = -1;
    private ComponentSampleMatch exact = ComponentSampleMatch.DEFAULT;
    private ItemStack exactSample = ItemStack.EMPTY;

    ComponentFilterScreen(ComponentFilterMenu menu, Inventory inventory, Component title) {
        super(title);
        this.menu = menu;
        this.inventory = inventory;
        exactSample = ComponentSampleMatch.sample(menu.getFilterStack());
        exact = ComponentSampleMatch.read(menu.getFilterStack());
        draft = ComponentRule.read(menu.getFilterStack());
        editMode = draft == null && exactSample.isEmpty() ? 0 : exactSample.isEmpty() ? 1 : 2;
        if (draft == null) draft = new ComponentRule("", "minecraft:custom_data", ComponentRule.Mode.EXISTS, "");
    }

    @Override public ComponentFilterMenu getMenu() { return menu; }
    @Override public boolean isPauseScreen() { return false; }

    @Override protected void init() {
        if (item != null) capture();
        item = component = value = null;
        choiceButtons.clear();
        left = (width - WIDTH) / 2;
        top = (height - PANEL_HEIGHT) / 2;
        String[] names = { "fields", "manual", "exact" };
        for (int i = 0; i < tabs.length; i++) {
            int index = i;
            tabs[i] = button(7 + 55 * i, 18, 52, 17, label("tab." + names[i]), b -> {
                if (item != null) capture();
                error = Component.empty();
                editMode = index;
                rebuildWidgets();
            });
        }
        if (editMode == 0) initSample();
        else if (editMode == 2) initExact();
        else initManual();
        button(7, PANEL_HEIGHT - 26, 79, 19, label("cancel"), b -> onClose());
        save = button(90, PANEL_HEIGHT - 26, 79, 19, label("save"), b -> submit());
        refresh();
    }

    private void initManual() {
        item = field(57, "item", ComponentRule.ID_LIMIT, draft.item());
        component = field(93, "component", ComponentRule.ID_LIMIT, draft.component());
        mode = button(7, 118, WIDTH - 14, 18, modeLabel(), b -> {
            capture();
            var modes = ComponentRule.Mode.values();
            draft = new ComponentRule(draft.item(), draft.component(), modes[(draft.mode().ordinal() + 1) % modes.length], draft.value());
            b.setMessage(modeLabel());
            refresh();
        });
        value = field(156, "value", ComponentRule.VALUE_LIMIT, draft.value());
    }

    private void initSample() {
        sameItem = button(7, 76, 48, 17, sameItemLabel(), b -> {
            picker.sameItem = !picker.sameItem;
            b.setMessage(sameItemLabel());
        });
        sameItem.setTooltip(Tooltip.create(label("same_item_hint")));
        for (int i = 0; i < ENTRIES_PER_PAGE; i++) {
            int index = i;
            choiceButtons.add(button(58, 39 + i * 18, 111, 17, Component.empty(), b -> {
                var choice = choiceAt(index);
                if (choice != null) picker.toggle(choice);
                error = Component.empty();
                refresh();
            }));
        }
        prev = button(58, 95, 18, 15, Component.literal("‹"), b -> { page--; refresh(); });
        next = button(151, 95, 18, 15, Component.literal("›"), b -> { page++; refresh(); });
    }

    private void initExact() {
        durability = button(58, 39, 111, 17, exactLabel("match_durability", exact.matchDurability()), b -> {
            exact = new ComponentSampleMatch(!exact.matchDurability(), exact.matchComponents(), exact.nbtMode());
            b.setMessage(exactLabel("match_durability", exact.matchDurability()));
        });
        durability.setTooltip(Tooltip.create(label("match_durability_hint")));
        components = button(58, 57, 111, 17, exactLabel("match_components", exact.matchComponents()), b -> {
            exact = new ComponentSampleMatch(exact.matchDurability(), !exact.matchComponents(), exact.nbtMode());
            b.setMessage(exactLabel("match_components", exact.matchComponents()));
            refresh();
        });
        components.setTooltip(Tooltip.create(label("match_components_hint")));
        nbtMode = button(58, 75, 111, 17, Component.literal("")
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
        return addRenderableWidget(new ExtendedButton(left + x, top + y, w, h, text, press));
    }

    private EditBox field(int y, String key, int max, String initial) {
        var box = new EditBox(font, left + 7, top + y, WIDTH - 14, 17, label(key));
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
        for (int i = 0; i < tabs.length; i++) tabs[i].active = !pending && i != editMode;
        if (editMode == 0) {
            sameItem.active = !pending;
            for (int i = 0; i < choiceButtons.size(); i++) {
                Button b = choiceButtons.get(i);
                var choice = choiceAt(i);
                b.visible = choice != null;
                b.active = choice != null && !pending;
                if (choice != null) {
                    String prefix = (picker.isSelected(choice) ? "[✓] " : "[ ] ") + (choice.nbt() ? "NBT: " : "");
                    b.setMessage(Component.literal(font.plainSubstrByWidth(prefix + choice.id(), 103)));
                    var tooltip = (choice.nbt() ? label("nbt_field") : label("component")).copy()
                            .append(": ").append(shorten(choice.id())).append("\n");
                    b.setTooltip(Tooltip.create(choice.value() == null ? tooltip.append(label("mode.exists"))
                            : tooltip.append(shorten(choice.value().toString()))));
                }
            }
            prev.visible = next.visible = !picker.choices.isEmpty();
            prev.active = !pending && page > 0;
            next.active = !pending && (page + 1) * ENTRIES_PER_PAGE < picker.choices.size();
        } else if (editMode == 1) {
            mode.active = !pending;
            item.setEditable(!pending);
            component.setEditable(!pending);
            boolean acceptsValue = draft.mode() != ComponentRule.Mode.EXISTS;
            value.setEditable(acceptsValue && !pending);
            value.setVisible(acceptsValue);
        } else {
            durability.active = !pending;
            components.active = !pending;
            nbtMode.active = !pending && exact.matchComponents();
        }
        save.active = !pending && !stale
                && (editMode == 1 || (editMode == 0 ? picker.rule() != null : !exactSample.isEmpty() || sampleDirty));
    }

    private static String shorten(String text) { return text.length() <= 160 ? text : text.substring(0, 157) + "..."; }

    private void submit() {
        if (pending || stale) return;
        if (editMode == 2) {
            // One packet: a rejected save cannot leave the sample and settings out of step.
            pending = true;
            error = Component.empty();
            refresh();
            PacketDistributor.sendToServer(new ComponentFilterEdit.SaveExact(
                    menu.containerId, sampleDirty, sampleDirty ? selectedExactSlot : -1, exact));
            return;
        }
        ComponentRule requested;
        if (editMode == 0) {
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
        if (!pending && button == 0 && (editMode == 0 || editMode == 2)) {
            int row = inventoryCell(x, y);
            if (row >= 0 || over(x, y, SAMPLE_X, SAMPLE_Y, SLOT, SLOT)) {
                var stack = row >= 0 ? stackAt(row) : ItemStack.EMPTY;
                if (editMode == 2) {
                    exactSample = stack.copyWithCount(1);
                    selectedExactSlot = stack.isEmpty() ? -1 : InventorySlotOrder.toInventoryIndex(row);
                    sampleDirty = true;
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
        return InventorySlotOrder.inventoryCellAt((int) Math.floor(x - left - INV_X), (int) Math.floor(y - top - INV_Y));
    }

    private ItemStack stackAt(int cell) { return inventory.getItem(InventorySlotOrder.toInventoryIndex(cell)); }

    private boolean over(double mx, double my, int x, int y, int w, int h) {
        return mx >= left + x && mx < left + x + w && my >= top + y && my < top + y + h;
    }

    @Override public void renderBackground(GuiGraphics g, int x, int y, float partial) {
        super.renderBackground(g, x, y, partial);
        RouterPanel.frame(g, left, top, PANEL_HEIGHT, TintColor.WHITE);
        boolean failed = !error.getString().isEmpty();
        RouterPanel.centered(g, font, failed ? error : title, left + WIDTH / 2, top + 5, WIDTH - 14,
                failed ? 0xff990000 : RouterPanel.TEXT);
        if (editMode == 1) {
            drawText(g, "item", 7, 45);
            drawText(g, "component", 7, 81);
            if (draft.mode() != ComponentRule.Mode.EXISTS) drawText(g, "value", 7, 144);
            return;
        }
        RouterPanel.centered(g, font, label("sample"), left + 31, top + 41, 48, RouterPanel.TEXT);
        RouterPanel.slot(g, left + SAMPLE_X, top + SAMPLE_Y);
        drawStack(g, SAMPLE_X, SAMPLE_Y, editMode == 2 ? exactSample : picker.sample, x, y);
        if (editMode == 2) {
            if (exactSample.isEmpty()) drawText(g, "pick_exact_sample", 7, 99);
        } else if (picker.choices.isEmpty()) {
            g.drawWordWrap(font, label(picker.sample.isEmpty() ? "pick_sample" : "no_sample_data"),
                    left + 59, top + 43, 108, RouterPanel.TEXT);
        } else {
            int pages = (picker.choices.size() + ENTRIES_PER_PAGE - 1) / ENTRIES_PER_PAGE;
            RouterPanel.centered(g, font, Component.literal((page + 1) + " / " + pages),
                    left + 113, top + 98, 72, RouterPanel.TEXT);
        }
        RouterPanel.inventory(g, left + INV_X, top + INV_Y);
        for (int cell = 0; cell < InventorySlotOrder.CELLS; cell++) {
            int dy = INV_Y + cell / 9 * SLOT + (cell >= 27 ? HOTBAR_GAP : 0);
            drawStack(g, INV_X + cell % 9 * SLOT, dy, stackAt(cell), x, y);
        }
    }

    private void drawText(GuiGraphics g, String key, int x, int y) {
        g.drawString(font, label(key), left + x, top + y, RouterPanel.TEXT, false);
    }

    private void drawStack(GuiGraphics g, int dx, int dy, ItemStack stack, int mx, int my) {
        int x = left + dx + 1, y = top + dy + 1;
        if (!stack.isEmpty()) {
            g.renderItem(stack, x, y);
            g.renderItemDecorations(font, stack, x, y);
        }
        if (!pending && over(mx, my, dx, dy, SLOT, SLOT)) {
            g.pose().pushPose();
            g.pose().translate(0, 0, 250);
            g.fill(x, y, x + 16, y + 16, 0x80ffffff);
            g.pose().popPose();
        }
    }

    @Override public void render(GuiGraphics g, int x, int y, float partial) {
        super.render(g, x, y, partial);
        if (!error.getString().isEmpty() && over(x, y, 0, 0, WIDTH, 17)) g.renderTooltip(font, error, x, y);
        if (editMode == 0 || editMode == 2) {
            int cell = inventoryCell(x, y);
            ItemStack stack = cell >= 0 ? stackAt(cell)
                    : over(x, y, SAMPLE_X, SAMPLE_Y, SLOT, SLOT) ? (editMode == 2 ? exactSample : picker.sample) : ItemStack.EMPTY;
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
