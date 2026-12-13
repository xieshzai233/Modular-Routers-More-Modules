package io.github.xieshzai233.routerlogistics.client;

import io.github.xieshzai233.routerlogistics.integration.PlayerPowerEdit;
import io.github.xieshzai233.routerlogistics.integration.PlayerPowerSettings;
import me.desht.modularrouters.container.ModuleMenu;
import me.desht.modularrouters.network.messages.OpenGuiMessage;
import net.minecraft.client.gui.GuiGraphics;
import me.desht.modularrouters.client.gui.widgets.button.BackButton;
import me.desht.modularrouters.client.util.TintColor;
import me.desht.modularrouters.client.util.ClientUtil;
import net.neoforged.neoforge.client.gui.widget.ExtendedButton;
import io.github.xieshzai233.routerlogistics.integration.PlayerPowerModule;
import net.minecraft.world.item.Items;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.inventory.MenuAccess;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.network.PacketDistributor;

/** A compact settings dialog. The stock ModuleMenu still supplies the locator and C-key entry point. */
final class PlayerPowerScreen extends Screen implements MenuAccess<ModuleMenu> {
    private static final int WIDTH = RouterPanel.WIDTH;
    private static final String KEY = "gui.mr_more_modules.player_power.";
    private final ModuleMenu menu;
    private final ItemStack icon;
    private final boolean curios = PlayerPowerSettings.hasCurios();
    private final java.util.List<Component> info = new java.util.ArrayList<>();
    private final ItemStack[] symbols = { new ItemStack(Items.DIAMOND_PICKAXE), new ItemStack(Items.IRON_CHESTPLATE),
            new ItemStack(Items.CHEST), new ItemStack(Items.AMETHYST_SHARD) };
    private TintColor tint = TintColor.WHITE;
    private int sections, left, top, panelHeight;

    PlayerPowerScreen(ModuleMenu menu, Inventory inventory, Component title) {
        super(title);
        this.menu = menu;
        icon = menu.getLocator().getModuleStack(inventory.player).copy();
        if (icon.getItem() instanceof PlayerPowerModule module) {
            module.addSettingsInformation(icon, info);
        }
        sections = PlayerPowerSettings.read(icon);
    }

    @Override public ModuleMenu getMenu() { return menu; }
    @Override public boolean isPauseScreen() { return false; }

    @Override protected void init() {
        panelHeight = curios ? 146 : 124;
        left = (width - WIDTH) / 2;
        top = (height - panelHeight) / 2;
        if (icon.getItem() instanceof PlayerPowerModule module) tint = RouterPanel.tint(module.getItemTint());
        addSection(PlayerPowerSettings.HOTBAR, "hotbar", 0);
        addSection(PlayerPowerSettings.EQUIPMENT, "equipment", 1);
        addSection(PlayerPowerSettings.BACKPACK, "backpack", 2);
        if (curios) addSection(PlayerPowerSettings.CURIOS, "curios", 3);
        if (menu.getLocator().routerPos() != null) {
            addRenderableWidget(new BackButton(left + 2, top + 1, b -> onClose()))
                    .setTooltip(Tooltip.create(Component.translatable(KEY + "back")));
        }
    }

    private void addSection(int bit, String name, int row) {
        var button = addRenderableWidget(new ExtendedButton(left + 29, top + 54 + row * 22, 139, 18,
                status(bit, name), b -> {
            sections ^= bit;
            b.setMessage(status(bit, name));
            PacketDistributor.sendToServer(new PlayerPowerEdit(menu.containerId, bit, (sections & bit) != 0));
        }));
        button.setTooltip(Tooltip.create(Component.translatable(KEY + name + ".hint")));
    }

    private Component status(int bit, String name) {
        boolean enabled = (sections & bit) != 0;
        return Component.translatable(KEY + name).append("  ").append(
                Component.translatable(KEY + (enabled ? "on" : "off")).withColor(enabled ? 0x80ff80 : 0xffaaaa));
    }

    @Override public void renderBackground(GuiGraphics g, int x, int y, float partial) {
        super.renderBackground(g, x, y, partial);
        RouterPanel.frame(g, left, top, panelHeight, tint);
        RouterPanel.centered(g, font, title, left + WIDTH / 2, top + 5, WIDTH - 36, RouterPanel.TEXT);
        RouterPanel.slot(g, left + 8, top + 23);
        g.renderItem(icon, left + 9, top + 24);
        if (info.size() >= 2) {
            var owner = Component.literal(info.get(0).getString());
            RouterPanel.centered(g, font, owner, left + 99, top + 18, 138, RouterPanel.TEXT);
            g.drawWordWrap(font, Component.literal(info.get(1).getString()), left + 31, top + 30, 137, RouterPanel.TEXT);
        }
        for (int i = 0; i < (curios ? 4 : 3); i++) {
            int rowY = top + 54 + i * 22;
            RouterPanel.slot(g, left + 8, rowY);
            g.renderItem(symbols[i], left + 9, rowY + 1);
        }
    }

    @Override public void render(GuiGraphics g, int x, int y, float partial) {
        super.render(g, x, y, partial);
        if (!icon.isEmpty() && x >= left + 7 && x < left + WIDTH - 7 && y >= top + 17 && y < top + 51)
            g.renderTooltip(font, icon, x, y);
    }

    @Override public boolean keyPressed(int key, int scan, int mods) {
        if (ClientUtil.isInvKey(key)) { onClose(); return true; }
        return super.keyPressed(key, scan, mods);
    }

    @Override public void onClose() {
        if (menu.getLocator().routerPos() != null)
            PacketDistributor.sendToServer(OpenGuiMessage.openRouter(menu.getLocator()));
        else if (minecraft != null && minecraft.player != null) minecraft.player.closeContainer();
        else super.onClose();
    }
}
