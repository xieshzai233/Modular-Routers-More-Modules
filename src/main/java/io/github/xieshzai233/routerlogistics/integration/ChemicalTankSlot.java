package io.github.xieshzai233.routerlogistics.integration;

import io.github.xieshzai233.routerlogistics.RouterLogistics;
import io.github.xieshzai233.routerlogistics.logic.TransferProbe;
import me.desht.modularrouters.block.tile.ModularRouterBlockEntity;
import mekanism.api.chemical.IChemicalHandler;
import net.minecraft.core.Direction;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.capabilities.BlockCapability;
import net.neoforged.neoforge.capabilities.ItemCapability;

/** The installed container is the inventory; this adapter never stores a separate chemical stack. */
public final class ChemicalTankSlot {
    private static final ResourceLocation ID = ResourceLocation.fromNamespaceAndPath("mekanism", "chemical_handler");
    /**
     * Mekanism owns this capability name. Creation is guarded so a mismatched registration degrades to
     * "no chemical support" instead of failing class initialisation and taking the mod down with it.
     */
    public static final ItemCapability<IChemicalHandler, Void> ITEM = createItem();
    public static final BlockCapability<IChemicalHandler, Direction> BLOCK = createBlock();

    private ChemicalTankSlot() {}

    private static ItemCapability<IChemicalHandler, Void> createItem() {
        try {
            return ItemCapability.createVoid(ID, IChemicalHandler.class);
        } catch (RuntimeException | LinkageError failure) {
            RouterLogistics.LOGGER.error("Chemical item capability {} is unavailable", ID, failure);
            return null;
        }
    }

    private static BlockCapability<IChemicalHandler, Direction> createBlock() {
        try {
            return BlockCapability.createSided(ID, IChemicalHandler.class);
        } catch (RuntimeException | LinkageError failure) {
            RouterLogistics.LOGGER.error("Chemical block capability {} is unavailable", ID, failure);
            return null;
        }
    }

    public static IChemicalHandler installed(ModularRouterBlockEntity router) {
        if (ITEM == null) return null;
        return TransferProbe.read(TransferProbe.Op.INSTALLED_CHEMICAL_TANK, () -> {
            ItemStack stack = router.getBufferItemStack();
            if (stack.isEmpty() || stack.getCount() != 1) return null;
            return router.getBufferCapability(ITEM);
        }, null);
    }

    /** Obtain an isolated item-backed handler for planning; never commit a simulation to the router. */
    public static IChemicalHandler onCopy(ItemStack copy) {
        if (ITEM == null) return null;
        return TransferProbe.read(TransferProbe.Op.STAGED_CHEMICAL_TANK, () -> copy.isEmpty() || copy.getCount() != 1
                ? null : copy.getCapability(ITEM), null);
    }
}
