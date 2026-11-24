package io.github.xieshzai233.routerlogistics.client;

import io.github.xieshzai233.routerlogistics.integration.ComponentFilterEdit;
import io.github.xieshzai233.routerlogistics.integration.ComponentFilterMenu;
import io.github.xieshzai233.routerlogistics.integration.ComponentRule;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.inventory.MenuAccess;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.Inventory;
import net.neoforged.neoforge.network.PacketDistributor;

final class ComponentFilterScreen extends Screen implements MenuAccess<ComponentFilterMenu> {
    private static final String KEY = "gui.routerlogistics.component_filter.";
    private static final int WIDTH = 206, HEIGHT = 181;
    private final ComponentFilterMenu menu;
    private ComponentRule draft;
    private Component error = Component.empty();
    private EditBox item, component, value;
    private Button mode, save;
    private boolean pending, stale;
    private int left, top;

    ComponentFilterScreen(ComponentFilterMenu menu, Inventory inventory, Component title) {
        super(title);
        this.menu = menu;
        draft = ComponentRule.read(menu.getFilterStack());
        if (draft == null) draft = new ComponentRule("", "minecraft:custom_data", ComponentRule.Mode.EXISTS, "");
    }

    @Override public ComponentFilterMenu getMenu() { return menu; }
    @Override public boolean isPauseScreen() { return false; }

    @Override protected void init() {
        if (item != null) capture();
        left = (width - WIDTH) / 2;
        top = (height - HEIGHT) / 2;
        item = field(30, "item", ComponentRule.ID_LIMIT, draft.item());
        component = field(61, "component", ComponentRule.ID_LIMIT, draft.component());
        mode = addRenderableWidget(Button.builder(modeLabel(), button -> {
            capture();
            var modes = ComponentRule.Mode.values();
            draft = new ComponentRule(draft.item(), draft.component(), modes[(draft.mode().ordinal() + 1) % modes.length], draft.value());
            button.setMessage(modeLabel());
            refresh();
        }).bounds(left + 10, top + 85, WIDTH - 20, 20).build());
        value = field(119, "value", ComponentRule.VALUE_LIMIT, draft.value());
        addRenderableWidget(Button.builder(label("cancel"), button -> onClose()).bounds(left + 10, top + 154, 88, 20).build());
        save = addRenderableWidget(Button.builder(label("save"), button -> submit()).bounds(left + WIDTH - 98, top + 154, 88, 20).build());
        refresh();
    }

    private EditBox field(int y, String key, int max, String initial) {
        var box = new EditBox(font, left + 10, top + y, WIDTH - 20, 17, label(key));
        box.setMaxLength(max);
        box.setValue(initial);
        return addRenderableWidget(box);
    }

    private Component modeLabel() { return label("mode." + draft.mode().getSerializedName()); }
    private static Component label(String suffix) { return Component.translatable(KEY + suffix); }

    private void capture() {
        draft = new ComponentRule(item.getValue(), component.getValue(), draft.mode(), value.getValue());
    }

    private void refresh() {
        mode.active = !pending;
        item.setEditable(!pending);
        component.setEditable(!pending);
        boolean acceptsValue = draft.mode() != ComponentRule.Mode.EXISTS;
        value.setEditable(acceptsValue && !pending);
        value.setVisible(acceptsValue);
        save.active = !pending && !stale;
    }

    private void submit() {
        if (pending || stale) return;
        capture();
        pending = true;
        error = Component.empty();
        refresh();
        PacketDistributor.sendToServer(new ComponentFilterEdit(menu.containerId, draft));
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

    @Override public void render(GuiGraphics g, int x, int y, float partial) {
        renderBackground(g, x, y, partial);
        g.fill(left, top, left + WIDTH, top + HEIGHT, 0xff242221);
        g.fill(left + 1, top + 1, left + WIDTH - 1, top + HEIGHT - 1, 0xffe4ddcf);
        g.fill(left + 2, top + 2, left + WIDTH - 2, top + 18, 0xff514637);
        g.drawCenteredString(font, title, left + WIDTH / 2, top + 6, 0xfff5ebd9);
        g.drawString(font, label("item"), left + 10, top + 20, 0xff312a22, false);
        g.drawString(font, label("component"), left + 10, top + 51, 0xff312a22, false);
        if (draft.mode() != ComponentRule.Mode.EXISTS) g.drawString(font, label("value"), left + 10, top + 109, 0xff312a22, false);
        g.drawWordWrap(font, error, left + 10, top + 137, WIDTH - 20, 0xff912b29);
        super.render(g, x, y, partial);
    }

    @Override public void onClose() {
        if (pending) return;
        if (minecraft != null && minecraft.player != null) {
            if (menu.getLocator().filterSlot() >= 0 && !stale) PacketDistributor.sendToServer(new ComponentFilterEdit.Close(menu.containerId));
            else minecraft.player.closeContainer();
        } else super.onClose();
    }
}
