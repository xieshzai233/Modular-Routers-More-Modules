package io.github.xieshzai233.routerlogistics.integration;

import me.desht.modularrouters.core.ModDataComponents;
import me.desht.modularrouters.logic.compiled.CompiledFluidModule.FluidModuleSettings;
import me.desht.modularrouters.logic.settings.TransferDirection;
import net.minecraft.world.item.ItemStack;

/** Wire format shared by the client and server, with no optional Ars Nouveau types. */
public final class SourceRouting {
    public static final int BASE_RANGE = 64, MAX_RANGE = 128, PER_RUN = 1_000;
    private SourceRouting() {}

    public static TransferDirection direction(ItemStack stack) {
        return stack.getOrDefault(ModDataComponents.FLUID_SETTINGS.get(), FluidModuleSettings.DEFAULT).direction();
    }

    public static FluidModuleSettings settings(TransferDirection direction) {
        // Reuse MR's synchronized direction field; no actual fluid settings apply to Source.
        return new FluidModuleSettings(0, direction, false, false);
    }
}
