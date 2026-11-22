package io.github.xieshzai233.routerlogistics.integration;

import java.util.OptionalLong;
import java.util.function.Predicate;

import io.github.xieshzai233.routerlogistics.logic.TransferProbe;
import me.desht.modularrouters.logic.ModuleTarget;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.fluids.FluidStack;

/** Observes a sided capability without loading chunks or changing any inventory. */
public final class RemoteInventory {
    private RemoteInventory() {}

    public static OptionalLong items(ServerLevel origin, ModuleTarget target, Predicate<ItemStack> filter) {
        if (!loaded(origin, target)) return OptionalLong.empty();
        return TransferProbe.read("remote item inventory", () -> readItems(target, filter), OptionalLong.empty());
    }

    private static OptionalLong readItems(ModuleTarget target, Predicate<ItemStack> filter) {
        var handler = target.getItemHandler().orElse(null);
        if (handler == null) return OptionalLong.empty();
        long total = 0;
        int slots = handler.getSlots();
        for (int slot = 0; slot < slots; slot++) {
            ItemStack stack = handler.getStackInSlot(slot);
            if (!stack.isEmpty() && filter.test(stack.copy())) total += stack.getCount();
        }
        return OptionalLong.of(total);
    }

    public static OptionalLong fluids(ServerLevel origin, ModuleTarget target, Predicate<FluidStack> filter) {
        if (!loaded(origin, target)) return OptionalLong.empty();
        return TransferProbe.read("remote fluid inventory", () -> readFluids(target, filter), OptionalLong.empty());
    }

    private static OptionalLong readFluids(ModuleTarget target, Predicate<FluidStack> filter) {
        var handler = target.getFluidHandler().orElse(null);
        if (handler == null) return OptionalLong.empty();
        long total = 0;
        int tanks = handler.getTanks();
        for (int tank = 0; tank < tanks; tank++) {
            FluidStack stack = handler.getFluidInTank(tank);
            if (!stack.isEmpty() && filter.test(stack.copy())) total += stack.getAmount();
        }
        return OptionalLong.of(total);
    }

    // The control module initially works in the router's own dimension only.
    private static boolean loaded(ServerLevel origin, ModuleTarget target) {
        return target != null && target.isSameWorld(origin) && origin.isLoaded(target.gPos.pos());
    }
}
