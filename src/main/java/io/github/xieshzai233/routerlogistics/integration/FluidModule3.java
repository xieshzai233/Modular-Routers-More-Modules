package io.github.xieshzai233.routerlogistics.integration;

import io.github.xieshzai233.routerlogistics.logic.TransferProbe;
import me.desht.modularrouters.ModularRouters;
import me.desht.modularrouters.block.tile.ModularRouterBlockEntity;
import me.desht.modularrouters.client.util.TintColor;
import me.desht.modularrouters.item.module.FluidModule2;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.level.Level;
import net.neoforged.neoforge.capabilities.Capabilities;

/** The stock fluid module with a dimension-aware bound target. */
public final class FluidModule3 extends FluidModule2 {
    @Override public boolean isRangeLimited() { return false; }
    @Override public TintColor getItemTint() { return TintColor.WHITE; }

    @Override public boolean canOperateInDimension(ResourceKey<Level> dimension) {
        return !ModularRouters.getDimensionBlacklist().test(dimension.location());
    }

    @Override public boolean isValidTarget(UseOnContext context) {
        return context.getLevel().isLoaded(context.getClickedPos()) && TransferProbe.read("Fluid Mk3 target binding",
                () -> context.getLevel().getCapability(Capabilities.FluidHandler.BLOCK,
                        context.getClickedPos(), context.getClickedFace()) != null, false);
    }

    /** The stock module's world-fluid fallback uses the router's level, not the bound dimension. */
    public static boolean allowExecution(ModularRouterBlockEntity router,
                                         me.desht.modularrouters.logic.ModuleTarget target) {
        if (!(router.getLevel() instanceof ServerLevel origin) || target == null) return false;
        if (ModularRouters.getDimensionBlacklist().test(origin.dimension().location())
                || ModularRouters.getDimensionBlacklist().test(target.gPos.dimension().location())) return false;
        ServerLevel remote = origin.getServer().getLevel(target.gPos.dimension());
        return remote != null && remote.isLoaded(target.gPos.pos())
                && !(origin == remote && target.gPos.pos().equals(router.getBlockPos()))
                && TransferProbe.read("Fluid Mk3 target probe", () -> target.getFluidHandler().isPresent(), false);
    }
}
