package io.github.xieshzai233.routerlogistics.client;

import io.github.xieshzai233.routerlogistics.integration.PlayerPowerEdit;
import io.github.xieshzai233.routerlogistics.integration.PlayerPowerSettings;
import me.desht.modularrouters.container.ModuleMenu;
import me.desht.modularrouters.network.messages.OpenGuiMessage;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.inventory.MenuAccess;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.network.PacketDistributor;

/** A compact settings dialog. The stock ModuleMenu still supplies the locator and C-key entry point. */
final class PlayerPowerScreen extends Screen implements MenuAccess<ModuleMenu> {
    private static final int WIDTH = 184, BUTTON_WIDTH = 74;
    private static final String KEY = "gui.mr_more_modules.player_power.";
    private final ModuleMenu menu;
    private final ItemStack icon;
    private final boolean curios = PlayerPowerSettings.hasCurios();
    private int sections, left, top, panelHeight;

    PlayerPowerScreen(ModuleMenu menu, Inventory inventory, Component title) {
        super(title);
        this.menu = menu;
        icon = menu.getLocator().getModuleStack(inventory.player).copy();
        sections = PlayerPowerSettings.read(icon);
    }

    @Override public ModuleMenu getMenu() { return menu; }
    @Override public boolean isPauseScreen() { return false; }

    @Override protected void init() {
        panelHeight = curios ? 135 : 113;
        left = (width - WIDTH) / 2;
        top = (height - panelHeight) / 2;
        addSection(PlayerPowerSettings.HOTBAR, "hotbar", 34);
        addSection(PlayerPowerSettings.EQUIPMENT, "equipment", 56);
        addSection(PlayerPowerSettings.BACKPACK, "backpack", 78);
        if (curios) addSection(PlayerPowerSettings.CURIOS, "curios", 100);
        if (menu.getLocator().routerPos() != null) {
            var back = addRenderableWidget(Button.builder(Component.literal("‹"), button ->
                    PacketDistributor.sendToServer(OpenGuiMessage.openRouter(menu.getLocator())))
                    .bounds(left + WIDTH - 23, top + 6, 16, 16).build());
            back.setTooltip(Tooltip.create(Component.translatable(KEY + "back")));
        }
    }

    private void addSection(int bit, String name, int y) {
        var button = addRenderableWidget(Button.builder(status(bit), b -> {
            sections ^= bit;
            b.setMessage(status(bit));
            PacketDistributor.sendToServer(new PlayerPowerEdit(menu.containerId, bit, (sections & bit) != 0));
        }).bounds(left + WIDTH - BUTTON_WIDTH - 12, top + y, BUTTON_WIDTH, 18).build());
        button.setTooltip(Tooltip.create(Component.translatable(KEY + name + ".hint")));
    }

    private Component status(int bit) {
        boolean enabled = (sections & bit) != 0;
        return Component.translatable(KEY + (enabled ? "on" : "off"))
                .withColor(enabled ? 0xb5ed94 : 0xd3d3d3);
    }

    @Override public void renderBackground(GuiGraphics g, int x, int y, float partial) {
        // Screen renders the background before its widgets. Draw the panel after the world blur.
        super.renderBackground(g, x, y, partial);
        g.fill(left, top, left + WIDTH, top + panelHeight, 0xff242221);
        g.fill(left + 1, top + 1, left + WIDTH - 1, top + panelHeight - 1, 0xffc4b8a3);
        g.fill(left + 2, top + 2, left + WIDTH - 2, top + 26, 0xff564637);
        g.fill(left + 3, top + 28, left + WIDTH - 3, top + panelHeight - 3, 0xffe4ddcf);
        g.fill(left + 2, top + 26, left + WIDTH - 2, top + 27, 0xffb68b4e);
        g.renderItem(icon, left + 8, top + 6);
        g.drawString(font, title, left + 29, top + 10, 0xfff5ebd9, false);
        drawSection(g, "hotbar", 34);
        drawSection(g, "equipment", 56);
        drawSection(g, "backpack", 78);
        if (curios) drawSection(g, "curios", 100);
    }

    private void drawSection(GuiGraphics g, String name, int y) {
        g.fill(left + 8, top + y - 1, left + WIDTH - 8, top + y + 19, 0xffd5cbbb);
        g.drawString(font, Component.translatable(KEY + name), left + 14, top + y + 5, 0xff312a22, false);
    }

    @Override public void onClose() {
        if (minecraft != null && minecraft.player != null) minecraft.player.closeContainer();
        else super.onClose();
    }
}
