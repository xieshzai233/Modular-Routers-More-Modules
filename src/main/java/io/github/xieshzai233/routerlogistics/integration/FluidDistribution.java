package io.github.xieshzai233.routerlogistics.integration;

import java.util.List;

import io.github.xieshzai233.routerlogistics.logic.Allocation;
import io.github.xieshzai233.routerlogistics.logic.FluidPass;
import net.neoforged.neoforge.fluids.FluidStack;
import net.neoforged.neoforge.fluids.capability.IFluidHandler;

/** Not called by any module since 0.5.0 (weighted/capacity strategies fall back to round-robin);
 * kept with its tests so proportional distribution can be reconnected.
 * Executes a distribution pass from an add-on-owned, exclusively held fluid buffer. */
public final class FluidDistribution {
    private FluidDistribution() {}

    public record Target(IFluidHandler handler, int weight) {
        public Target {
            if (weight <= 0) throw new IllegalArgumentException("Weight must be positive");
        }
    }

    public record Result(FluidStack remaining, int moved, int nextTarget, int uncertainTarget,
                         int uncertainOffer, RuntimeException fault, List<Integer> confirmedTargets) {
        /** The caller must journal the ambiguous offer outside the usable balance. */
        public boolean mustLock() { return uncertainTarget >= 0; }
    }

    static int plannedAmount(FluidStack sample, List<Target> targets, int cursor, Allocation.FluidStrategy strategy) {
        return plannedAmount(sample, targets, cursor, strategy, null);
    }

    static int plannedAmount(FluidStack sample, List<Target> targets, int cursor,
                             Allocation.FluidStrategy strategy, long[] carry) {
        return FluidPass.plannedAmount(ports(sample, targets), sample.getAmount(), cursor, strategy, carry);
    }

    /** Caller must prevent re-entry and exclude targets that resolve to the source buffer itself. */
    public static Result distribute(FluidStack buffer, List<Target> targets, int budget, int cursor,
                                    Allocation.FluidStrategy strategy) {
        return distribute(buffer, targets, budget, cursor, strategy, null);
    }

    static Result distribute(FluidStack buffer, List<Target> targets, int budget, int cursor,
                             Allocation.FluidStrategy strategy, long[] carry) {
        int amount = buffer.getAmount();
        var result = FluidPass.distribute(ports(buffer, targets), Math.min(amount, budget), cursor, strategy, carry);
        // An ambiguous fill may already have been accepted: exclude it from the usable balance; the caller journals it.
        int retained = Math.max(0, amount - result.moved() - result.uncertainOffer());
        return new Result(buffer.copyWithAmount(retained), result.moved(), result.nextTarget(),
                result.uncertainTarget(), result.uncertainOffer(), result.fault(), result.confirmedTargets());
    }

    private static List<FluidPass.Target> ports(FluidStack sample, List<Target> targets) {
        return targets.stream().map(target -> new FluidPass.Target(target.weight(),
                offered -> fill(target, sample, offered, IFluidHandler.FluidAction.SIMULATE),
                offered -> fill(target, sample, offered, IFluidHandler.FluidAction.EXECUTE))).toList();
    }

    private static int fill(Target target, FluidStack buffer, int amount, IFluidHandler.FluidAction action) {
        return target.handler() == null ? 0 : target.handler().fill(buffer.copyWithAmount(amount), action);
    }
}
