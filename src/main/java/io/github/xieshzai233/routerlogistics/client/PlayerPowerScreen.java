package io.github.xieshzai233.routerlogistics.client;

import io.github.xieshzai233.routerlogistics.integration.PlayerPowerEdit;
import io.github.xieshzai233.routerlogistics.integration.PlayerPowerModule;
import io.github.xieshzai233.routerlogistics.integration.PlayerPowerSettings;
import me.desht.modularrouters.client.gui.MouseOverHelp;
import me.desht.modularrouters.client.gui.widgets.button.BackButton;
import me.desht.modularrouters.client.util.ClientUtil;
import me.desht.modularrouters.container.ModuleMenu;
import me.desht.modularrouters.network.messages.OpenGuiMessage;
import me.desht.modularrouters.util.MiscUtil;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.inventory.MenuAccess;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.neoforged.neoforge.client.gui.widget.ExtendedButton;
import net.neoforged.neoforge.network.PacketDistributor;

import java.util.ArrayList;
import java.util.List;

/** Settings only. Do not expose the stock ModuleMenu's invisible slots to container clicks. */
final class PlayerPowerScreen extends Screen implements MenuAccess<ModuleMenu> {
    private static final int WIDTH = 192, HEIGHT = 98;
    private static final String KEY = "gui.mr_more_modules.player_power.";
    private static final ResourceLocation PANEL = MiscUtil.RL("textures/gui/module.png");
    private static final ResourceLocation WIDGETS = MiscUtil.RL("textures/gui/widgets.png");
    private final ModuleMenu menu;
    private final ItemStack icon;
    private final List<Component> info = new ArrayList<>();
    private final List<Section> controls = new ArrayList<>();
    private MouseOverHelp.Button help;
    private int sections, left, top;

    PlayerPowerScreen(ModuleMenu menu, Inventory inventory, Component title) {
        super(title);
        this.menu = menu;
        icon = menu.getLocator().getModuleStack(inventory.player).copy();
        if (icon.getItem() instanceof PlayerPowerModule module) module.addSettingsInformation(icon, info);
        sections = PlayerPowerSettings.read(icon);
    }

    @Override public ModuleMenu getMenu() { return menu; }
    @Override public boolean isPauseScreen() { return false; }

    @Override protected void init() {
        left = (width - WIDTH) / 2;
        top = (height - HEIGHT) / 2;
        boolean wasActive = help != null && help.isToggled();
        help = addRenderableWidget(new MouseOverHelp.Button(left + 175, top + 1));
        help.setToggled(wasActive);
        if (menu.getLocator().routerPos() != null) {
            addRenderableWidget(new BackButton(left + 2, top + 1, b -> onClose()))
                    .setTooltip(Tooltip.create(Component.translatable(KEY + "back")));
        }
        controls.clear();
        addSection(PlayerPowerSettings.HOTBAR, "hotbar", new ItemStack(Items.DIAMOND_PICKAXE));
        addSection(PlayerPowerSettings.EQUIPMENT, "equipment", new ItemStack(Items.IRON_CHESTPLATE));
        addSection(PlayerPowerSettings.BACKPACK, "backpack", new ItemStack(Items.CHEST));
        if (PlayerPowerSettings.hasCurios()) {
            addSection(PlayerPowerSettings.CURIOS, "curios", new ItemStack(Items.AMETHYST_SHARD));
        }
    }

    private void addSection(int bit, String name, ItemStack symbol) {
        int index = controls.size();
        int x = left + 9 + 92 * (index % 2), y = top + 50 + 21 * (index / 2);
        controls.add(addRenderableWidget(new Section(x, y, bit, name, symbol)));
    }

    private Component status(int bit, String name) {
        return Component.translatable(KEY + name).append("  ")
                .append(Component.translatable(KEY + ((sections & bit) != 0 ? "on" : "off")));
    }

    private final class Section extends ExtendedButton {
        private final int bit;
        private final Component label, hint;
        private final ItemStack symbol;

        Section(int x, int y, int bit, String name, ItemStack symbol) {
            super(x, y, 80, 18, PlayerPowerScreen.this.status(bit, name), b -> {
                sections ^= bit;
                b.setMessage(PlayerPowerScreen.this.status(bit, name));
                PacketDistributor.sendToServer(new PlayerPowerEdit(menu.containerId, bit, (sections & bit) != 0));
            });
            this.bit = bit;
            this.symbol = symbol;
            label = Component.translatable(KEY + name);
            hint = Component.translatable(KEY + name + ".hint");
        }

        @Override public void renderWidget(GuiGraphics g, int mx, int my, float partial) {
            int x = getX(), y = getY();
            g.blit(PANEL, x, y, 77, 74, 18, 18);
            g.renderItem(symbol, x + 1, y + 1);
            var textFont = PlayerPowerScreen.this.font;
            g.drawString(textFont, textFont.plainSubstrByWidth(label.getString(), 44), x + 20, y + 5, RouterPanel.TEXT, false);
            g.blit(WIDGETS, x + 64, y + 1, isHoveredOrFocused() ? 32 : 16, 0, 16, 16);
            g.blit(WIDGETS, x + 64, y + 1, (sections & bit) != 0 ? 32 : 48, 32, 16, 16);
        }
    }

    @Override public void renderBackground(GuiGraphics g, int x, int y, float partial) {
        super.renderBackground(g, x, y, partial);
        // Keep the native module border, repeating only blank rows and the centre of the inset.
        g.blit(PANEL, left, top, 0, 0, WIDTH, 15);
        for (int row = 15; row < HEIGHT - 5; row += 10)
            g.blit(PANEL, left, top + row, 0, 4, WIDTH, Math.min(10, HEIGHT - 5 - row));
        g.blit(PANEL, left, top + HEIGHT - 5, 9, 193, 96, 5);
        g.blit(PANEL, left + 96, top + HEIGHT - 5, 87, 193, 96, 5);
        RouterPanel.centered(g, font, title, left + 96, top + 5, 156, RouterPanel.TEXT);
        for (int row = 0; row < 28; row += 14) {
            int v = row == 0 ? 16 : 56;
            g.blit(PANEL, left + 7, top + 17 + row, 68, v, 51, 14);
            for (int col = 58; col < 134; col += 38)
                g.blit(PANEL, left + col, top + 17 + row, 70, v, 38, 14);
            g.blit(PANEL, left + 134, top + 17 + row, 71, v, 51, 14);
        }
        g.blit(PANEL, left + 12, top + 22, 77, 74, 18, 18);
        g.renderItem(icon, left + 13, top + 23);
        g.blit(WIDGETS, left + 161, top + 23, 240, 0, 16, 16);
        for (int i = 0; i < Math.min(2, info.size()); i++) {
            var line = font.plainSubstrByWidth(info.get(i).getString(), 122);
            g.drawString(font, line, left + 36, top + 20 + i * 12, RouterPanel.TEXT, false);
        }
    }

    @Override public void render(GuiGraphics g, int x, int y, float partial) {
        super.render(g, x, y, partial);
        if (x >= left + 7 && x < left + 185 && y >= top + 17 && y < top + 45) {
            if (help.isToggled()) {
                var details = Component.translatable(KEY + "info.hint");
                for (int i = 0; i < Math.min(2, info.size()); i++) details.append("\n").append(info.get(i));
                showHelp(g, left + 7, top + 17, 178, 28, details, x, y);
            } else if (!icon.isEmpty()) g.renderTooltip(font, icon, x, y);
        }
        for (Section section : controls) {
            if (!section.isMouseOver(x, y)) continue;
            var details = section.getMessage().copy().append("\n").append(section.hint);
            if (help.isToggled()) {
                showHelp(g, section.getX(), section.getY(), 80, 18,
                        details.append("\n").append(Component.translatable(KEY + "toggle.hint")), x, y);
            } else g.renderTooltip(font, font.split(details, 170), x, y);
            break;
        }
    }

    // MouseOverHelp's foreground event is only fired for AbstractContainerScreen.
    private void showHelp(GuiGraphics g, int x, int y, int w, int h, Component text, int mx, int my) {
        g.fill(x, y, x + w, y + h, 0x6040FFFF);
        g.renderOutline(x, y, w, h, 0xC0000000);
        g.renderTooltip(font, font.split(text, Math.min(180, Math.max(60, width / 2 - 20))), mx, my);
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
