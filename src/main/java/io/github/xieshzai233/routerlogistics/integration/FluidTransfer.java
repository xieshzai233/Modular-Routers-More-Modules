package io.github.xieshzai233.routerlogistics.integration;

import java.util.Objects;
import java.util.function.Predicate;
import java.util.function.Supplier;

import io.github.xieshzai233.routerlogistics.logic.TransferProbe;
import io.github.xieshzai233.routerlogistics.logic.TransferSettlement;
import me.desht.modularrouters.block.tile.ModularRouterBlockEntity;
import me.desht.modularrouters.logic.settings.TransferDirection;
import net.minecraft.nbt.CompoundTag;
import net.neoforged.neoforge.fluids.FluidStack;
import net.neoforged.neoforge.fluids.capability.IFluidHandler;
import net.neoforged.neoforge.fluids.capability.IFluidHandler.FluidAction;
import net.neoforged.neoforge.fluids.capability.IFluidHandlerItem;

final class FluidTransfer {
    private FluidTransfer() {}

    /** Each buffer mutation must sync the resulting container, even when a handler throws. */
    static IFluidHandler buffer(ModularRouterBlockEntity router, IFluidHandlerItem item) {
        return new IFluidHandler() {
            public int getTanks() { return item.getTanks(); }
            public FluidStack getFluidInTank(int slot) { return item.getFluidInTank(slot); }
            public int getTankCapacity(int slot) { return item.getTankCapacity(slot); }
            public boolean isFluidValid(int slot, FluidStack stack) { return item.isFluidValid(slot, stack); }
            public int fill(FluidStack stack, FluidAction action) {
                return invoke(action, () -> item.fill(stack, action));
            }
            public FluidStack drain(FluidStack stack, FluidAction action) {
                return invoke(action, () -> item.drain(stack, action));
            }
            public FluidStack drain(int max, FluidAction action) {
                return invoke(action, () -> item.drain(max, action));
            }
            private <T> T invoke(FluidAction action, Supplier<T> call) {
                if (!action.execute()) return call.get();
                try {
                    return call.get();
                } finally {
                    router.setChanged();
                    router.setBufferItemStack(Objects.requireNonNull(item.getContainer(), "Null fluid container"));
                }
            }
        };
    }

    static FluidStack sample(IFluidHandler source, int max, Predicate<FluidStack> filter,
                             java.util.function.ToIntFunction<FluidStack> capacity) {
        return TransferProbe.read(TransferProbe.Op.FLUID_TRANSFER_SIMULATION, () -> {
            for (int i = 0; i < source.getTanks(); i++) {
                var contents = source.getFluidInTank(i);
                if (contents == null || contents.isEmpty() || !filter.test(contents)) continue;
                var candidate = source.drain(contents.copyWithAmount(max), FluidAction.SIMULATE);
                if (candidate == null || candidate.isEmpty() || candidate.getAmount() > max
                        || !FluidStack.isSameFluidSameComponents(contents, candidate)) continue;
                int room = capacity.applyAsInt(candidate.copy());
                if (room > 0 && room <= candidate.getAmount()) return candidate.copyWithAmount(room);
            }
            return FluidStack.EMPTY;
        }, FluidStack.EMPTY);
    }

    static int move(ModularRouterBlockEntity router, CompoundTag state, String target, String pauseKey,
                    TransferDirection direction, IFluidHandler source, IFluidHandler destination,
                    int max, Predicate<FluidStack> filter, net.minecraft.world.item.ItemStack module) {
        var request = sample(source, max, filter, batch -> destination.fill(batch, FluidAction.SIMULATE));
        return execute(router, state, target, pauseKey, direction, source, destination, request, false, module);
    }

    static int execute(ModularRouterBlockEntity router, CompoundTag state, String target, String pauseKey,
                       TransferDirection direction, IFluidHandler source, IFluidHandler destination,
                       FluidStack request, boolean world, net.minecraft.world.item.ItemStack module) {
        if (request.isEmpty() || !FluidRemainder.canRun(module.getCount())) return 0;
        var lookup = router.nonNullLevel().registryAccess();
        var template = TransferProbe.read(TransferProbe.Op.RETURN_BALANCE_ENCODING, () -> request.saveOptional(lookup) instanceof CompoundTag tag
                && !tag.isEmpty() ? tag : null, null);
        if (template == null) return 0;
        // Never attach new spendable volume to an item that can be split.
        if (module.getMaxStackSize() != 1) {
            module.set(net.minecraft.core.component.DataComponents.MAX_STACK_SIZE, 1);
            router.setChanged();
        }
        var origin = TransferJournal.origin(router);
        var result = TransferSettlement.move(request, FluidStack::getAmount, FluidStack::isSameFluidSameComponents,
                batch -> source.drain(batch, FluidAction.EXECUTE), batch -> destination.fill(batch, FluidAction.EXECUTE),
                batch -> world && direction == TransferDirection.TO_ROUTER ? 0 : source.fill(batch, FluidAction.EXECUTE),
                (stack, amount) -> stack.copyWithAmount(amount.intValue()));
        int charge = (int) result.quotaCharge();
        if (charge > 0) router.transferredFluid(charge, direction);
        if (result.pending() != null) {
            var pending = result.pending();
            if (pending.stage() == TransferSettlement.Stage.REFUND_REFUSED) {
                FluidRemainder.storeAmount(state, template, (int) pending.amount());
            } else {
                TransferJournal.fault(router, state, origin, pauseKey, target, direction, "fluid", pending.stage(),
                        () -> pending.sample().saveOptional(lookup), pending.amount(), result.fault());
            }
        }
        return (int) result.delivered();
    }
}
