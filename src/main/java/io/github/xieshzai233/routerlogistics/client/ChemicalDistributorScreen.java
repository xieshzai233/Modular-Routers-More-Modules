package io.github.xieshzai233.routerlogistics.client;

import me.desht.modularrouters.container.ModuleMenu;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.Inventory;

/** Separate screen type lets JEI register chemical ghost targets without affecting fluid modules. */
final class ChemicalDistributorScreen extends StockDistributorScreen {
    ChemicalDistributorScreen(ModuleMenu menu, Inventory inventory, Component title) {
        super(menu, inventory, title, TransferDirectionIcons.ultimateChemicalTank());
    }
}
