package io.github.xieshzai233.routerlogistics.client;

import io.github.xieshzai233.routerlogistics.integration.PlayerPowerEdit;
import io.github.xieshzai233.routerlogistics.integration.PlayerPowerSettings;
import me.desht.modularrouters.client.gui.module.ModuleScreen;
import me.desht.modularrouters.container.ModuleMenu;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.Inventory;
import net.neoforged.neoforge.network.PacketDistributor;

/** Keeps the stock menu, inventory, filter and navigation; uses its vacant upper panel. */
final class PlayerPowerScreen extends ModuleScreen {
    private int sections;

    PlayerPowerScreen(ModuleMenu menu, Inventory inventory, Component title) {
        super(menu, inventory, title);
        sections = PlayerPowerSettings.read(moduleItemStack);
    }

    @Override public void init() {
        super.init();
        addSection(PlayerPowerSettings.HOTBAR, "hotbar", 72, 23);
        addSection(PlayerPowerSettings.EQUIPMENT, "equipment", 128, 23);
        addSection(PlayerPowerSettings.BACKPACK, "backpack", 72, 44);
        if (PlayerPowerSettings.hasCurios()) addSection(PlayerPowerSettings.CURIOS, "curios", 128, 44);
    }

    private void addSection(int bit, String name, int x, int y) {
        var button = addRenderableWidget(Button.builder(label(name, (sections & bit) != 0), b -> {
            boolean enabled = (sections & bit) == 0;
            sections ^= bit;
            b.setMessage(label(name, enabled));
            PacketDistributor.sendToServer(new PlayerPowerEdit(menu.containerId, bit, enabled));
        }).bounds(leftPos + x, topPos + y, 54, 18).build());
        button.setTooltip(Tooltip.create(Component.translatable("gui.routerlogistics.player_power." + name + ".hint")));
    }

    private static Component label(String name, boolean enabled) {
        return Component.translatable("gui.routerlogistics.player_power." + name).append(" ")
                .append(Component.translatable("gui.routerlogistics.player_power." + (enabled ? "on" : "off")));
    }
}
