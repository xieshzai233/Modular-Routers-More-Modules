package io.github.xieshzai233.routerlogistics.integration;

import java.util.ArrayList;
import java.util.List;
import java.util.Objects;

import io.github.xieshzai233.routerlogistics.logic.Allocation;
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
                         RuntimeException fault) {
        /** The caller must lock the buffer until the ambiguous external insertion is reconciled. */
        public boolean mustLock() { return uncertainTarget >= 0; }
    }

    /** Caller must prevent re-entry and exclude targets that resolve to the source buffer itself. */
    public static Result distribute(FluidStack buffer, List<Target> targets, int budget, int cursor,
                                    Allocation.FluidStrategy strategy) {
        Objects.requireNonNull(strategy);
        int amount = buffer.getAmount();
        int allowance = Math.min(amount, budget);
        int size = targets.size();
        if (allowance <= 0 || size == 0) return new Result(buffer.copy(), 0, cursor, -1, null);
        int start = Math.floorMod(cursor, size);
        List<Allocation.FluidTarget> capacities = new ArrayList<>(size);
        for (Target target : targets) {
            int accepted = target.handler() == null ? 0
                    : target.handler().fill(buffer.copyWithAmount(allowance), IFluidHandler.FluidAction.SIMULATE);
            if (accepted < 0 || accepted > allowance) throw new IllegalStateException("Invalid simulated fill amount");
            capacities.add(new Allocation.FluidTarget(target.weight(), accepted));
        }
        int[] plan = Allocation.fluid(capacities, allowance, start, strategy);
        int moved = 0;
        int next = start;
        for (int offset = 0; offset < size; offset++) {
            int index = (int) (((long) start + offset) % size);
            int offer = plan[index];
            if (offer == 0) continue;
            try {
                int accepted = targets.get(index).handler().fill(buffer.copyWithAmount(offer), IFluidHandler.FluidAction.EXECUTE);
                if (accepted < 0 || accepted > offer) throw new IllegalStateException("Invalid actual fill amount");
                moved += accepted;
                if (accepted > 0) next = (index + 1) % size;
            } catch (RuntimeException fault) {
                // Preserve confirmed debits only. An unconfirmed offer must not be sent a second time.
                return new Result(buffer.copyWithAmount(amount - moved), moved, next, index, fault);
            }
        }
        return new Result(buffer.copyWithAmount(amount - moved), moved, next, -1, null);
    }
}
