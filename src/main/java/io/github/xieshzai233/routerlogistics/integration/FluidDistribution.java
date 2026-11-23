package io.github.xieshzai233.routerlogistics.integration;

import java.util.List;

import io.github.xieshzai233.routerlogistics.logic.Allocation;
import io.github.xieshzai233.routerlogistics.logic.FluidPass;
import net.neoforged.neoforge.fluids.FluidStack;
import net.neoforged.neoforge.fluids.capability.IFluidHandler;

/** Executes a distribution pass from an add-on-owned, exclusively held fluid buffer. */
public final class FluidDistribution {
    private FluidDistribution() {}

    public record Target(IFluidHandler handler, int weight) {
        public Target {
            if (weight <= 0) throw new IllegalArgumentException("Weight must be positive");
        }
    }

    public record Result(FluidStack remaining, int moved, int nextTarget, int uncertainTarget,
                         int uncertainOffer, RuntimeException fault) {
        /** The caller must journal the ambiguous offer outside the usable balance. */
        public boolean mustLock() { return uncertainTarget >= 0; }
    }

    /** Caller must prevent re-entry and exclude targets that resolve to the source buffer itself. */
    public static Result distribute(FluidStack buffer, List<Target> targets, int budget, int cursor,
                                    Allocation.FluidStrategy strategy) {
        int amount = buffer.getAmount();
        var ports = targets.stream().map(target -> new FluidPass.Target(target.weight(),
                offered -> fill(target, buffer, offered, IFluidHandler.FluidAction.SIMULATE),
                offered -> fill(target, buffer, offered, IFluidHandler.FluidAction.EXECUTE))).toList();
        var result = FluidPass.distribute(ports, Math.min(amount, budget), cursor, strategy);
        // An ambiguous fill may already have been accepted: exclude it from the usable balance; the caller journals it.
        int retained = Math.max(0, amount - result.moved() - result.uncertainOffer());
        return new Result(buffer.copyWithAmount(retained), result.moved(), result.nextTarget(),
                result.uncertainTarget(), result.uncertainOffer(), result.fault());
    }

    private static int fill(Target target, FluidStack buffer, int amount, IFluidHandler.FluidAction action) {
        return target.handler() == null ? 0 : target.handler().fill(buffer.copyWithAmount(amount), action);
    }
}
