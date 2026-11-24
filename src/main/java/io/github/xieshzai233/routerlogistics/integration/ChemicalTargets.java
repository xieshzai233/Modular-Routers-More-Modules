package io.github.xieshzai233.routerlogistics.integration;

import io.github.xieshzai233.routerlogistics.logic.TransferProbe;
import me.desht.modularrouters.ModularRouters;
import me.desht.modularrouters.block.tile.ModularRouterBlockEntity;
import me.desht.modularrouters.logic.ModuleTarget;
import mekanism.api.chemical.IChemicalHandler;
import net.minecraft.server.level.ServerLevel;

/** Resolves the exact stored face and dimension; missing targets never fall back to the local world. */
final class ChemicalTargets {
    private ChemicalTargets() {}

    static IChemicalHandler resolve(ModularRouterBlockEntity router, ModuleTarget target, boolean crossDimension) {
        if (!(router.getLevel() instanceof ServerLevel origin) || target == null
                || ChemicalTankSlot.BLOCK == null) return null;
        var dimension = target.gPos.dimension();
        if (!crossDimension && !origin.dimension().equals(dimension)) return null;
        if (crossDimension && (ModularRouters.getDimensionBlacklist().test(origin.dimension().location())
                || ModularRouters.getDimensionBlacklist().test(dimension.location()))) return null;
        ServerLevel level = origin.getServer().getLevel(dimension);
        if (level == null || !level.isLoaded(target.gPos.pos())
                || level == origin && target.gPos.pos().equals(router.getBlockPos())) return null;
        return TransferProbe.read(TransferProbe.Op.CHEMICAL_BOUND_TARGET, () -> target.getCapability(ChemicalTankSlot.BLOCK)
                .orElse(null), null);
    }
}
