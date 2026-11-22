package io.github.xieshzai233.routerlogistics.integration;

import io.github.xieshzai233.routerlogistics.logic.TransferProbe;
import me.desht.modularrouters.block.tile.ModularRouterBlockEntity;
import mekanism.api.chemical.IChemicalHandler;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.capabilities.BlockCapability;
import net.neoforged.neoforge.capabilities.ItemCapability;
import net.minecraft.core.Direction;

/** The installed container is the inventory; this adapter never stores a separate chemical stack. */
public final class ChemicalTankSlot {
    private static final ResourceLocation ID = ResourceLocation.fromNamespaceAndPath("mekanism", "chemical_handler");
    public static final ItemCapability<IChemicalHandler, Void> ITEM = ItemCapability.createVoid(ID, IChemicalHandler.class);
    public static final BlockCapability<IChemicalHandler, Direction> BLOCK = BlockCapability.createSided(ID, IChemicalHandler.class);

    private ChemicalTankSlot() {}

    public static IChemicalHandler installed(ModularRouterBlockEntity router) {
        return TransferProbe.read("installed chemical tank", () -> {
            ItemStack stack = router.getBufferItemStack();
            if (stack.isEmpty() || stack.getCount() != 1) return null;
            return router.getBufferCapability(ITEM);
        }, null);
    }

    /** Obtain an isolated item-backed handler for planning; never commit a simulation to the router. */
    public static IChemicalHandler onCopy(ItemStack copy) {
        return TransferProbe.read("staged chemical tank", () -> copy.isEmpty() || copy.getCount() != 1
                ? null : copy.getCapability(ITEM), null);
    }
}
