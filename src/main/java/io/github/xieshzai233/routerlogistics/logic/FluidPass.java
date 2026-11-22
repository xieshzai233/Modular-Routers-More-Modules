package io.github.xieshzai233.routerlogistics.logic;

import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.function.IntUnaryOperator;

/** Shared by the fluid handler adapter and registry-independent tests. */
public final class FluidPass {
    private FluidPass() {}

    public record Target(int weight, IntUnaryOperator simulate, IntUnaryOperator execute) {}

    public record Result(int moved, int nextTarget, int uncertainTarget, RuntimeException fault) {}

    public static Result distribute(List<Target> targets, int allowance, int cursor, Allocation.FluidStrategy strategy) {
        Objects.requireNonNull(strategy);
        int size = targets.size();
        if (allowance <= 0 || size == 0) return new Result(0, cursor, -1, null);
        int start = Math.floorMod(cursor, size);
        List<Allocation.FluidTarget> capacities = new ArrayList<>(size);
        for (Target target : targets) {
            int accepted = checked(target.simulate().applyAsInt(allowance), allowance);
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
                int accepted = checked(targets.get(index).execute().applyAsInt(offer), offer);
                moved += accepted;
                if (accepted > 0) next = (index + 1) % size;
            } catch (RuntimeException fault) {
                return new Result(moved, next, index, fault);
            }
        }
        return new Result(moved, next, -1, null);
    }

    private static int checked(int actual, int offer) {
        if (actual < 0 || actual > offer) throw new IllegalStateException("Invalid fluid fill amount");
        return actual;
    }
}
