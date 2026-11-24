package io.github.xieshzai233.routerlogistics.logic;

import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.function.IntUnaryOperator;

/**
 * Shared by the fluid handler adapter and registry-independent tests.
 * Since 0.5.0 only {@link #refund} is called at runtime; the plan/distribute methods are kept, unwired,
 * so proportional distribution can be reconnected.
 */
public final class FluidPass {
    private FluidPass() {}

    public record Target(int weight, IntUnaryOperator simulate, IntUnaryOperator execute) {}

    public record Result(int moved, int nextTarget, int uncertainTarget, int uncertainOffer,
                         RuntimeException fault, List<Integer> confirmedTargets) {}

    private static int[] plan(List<Target> targets, int allowance, int cursor, Allocation.FluidStrategy strategy) {
        return plan(targets, allowance, cursor, strategy, null);
    }

    private static int[] plan(List<Target> targets, int allowance, int cursor,
                              Allocation.FluidStrategy strategy, long[] carry) {
        Objects.requireNonNull(strategy);
        List<Allocation.FluidTarget> capacities = new ArrayList<>(targets.size());
        for (Target target : targets) {
            int accepted = TransferProbe.read(TransferProbe.Op.FLUID_FILL_SIMULATION,
                    () -> checked(target.simulate().applyAsInt(allowance), allowance), 0);
            capacities.add(new Allocation.FluidTarget(target.weight(), accepted));
        }
        return carry == null ? Allocation.fluid(capacities, allowance, cursor, strategy)
                : Allocation.fluidFair(capacities, allowance, cursor, strategy, carry);
    }

    public static int plannedAmount(List<Target> targets, int allowance, int cursor, Allocation.FluidStrategy strategy) {
        return plannedAmount(targets, allowance, cursor, strategy, null);
    }

    public static int plannedAmount(List<Target> targets, int allowance, int cursor,
                                    Allocation.FluidStrategy strategy, long[] carry) {
        if (allowance <= 0 || targets.isEmpty()) return 0;
        int amount = 0;
        int[] plan = carry == null ? plan(targets, allowance, cursor, strategy)
                : plan(targets, allowance, cursor, strategy, carry.clone());
        for (int grant : plan) amount += grant;
        return amount;
    }

    public static Result distribute(List<Target> targets, int allowance, int cursor, Allocation.FluidStrategy strategy) {
        return distribute(targets, allowance, cursor, strategy, null);
    }

    public static Result distribute(List<Target> targets, int allowance, int cursor,
                                   Allocation.FluidStrategy strategy, long[] carry) {
        int size = targets.size();
        if (allowance <= 0 || size == 0) return new Result(0, cursor, -1, 0, null, List.of());
        int start = Math.floorMod(cursor, size);
        int[] plan = plan(targets, allowance, start, strategy, carry);
        int moved = 0;
        int next = start;
        var confirmed = new ArrayList<Integer>();
        for (int offset = 0; offset < size; offset++) {
            int index = (int) (((long) start + offset) % size);
            int offer = plan[index];
            if (offer == 0) continue;
            try {
                int accepted = checked(targets.get(index).execute().applyAsInt(offer), offer);
                moved += accepted;
                if (accepted > 0) {
                    next = (index + 1) % size;
                    confirmed.add(index);
                }
            } catch (RuntimeException fault) {
                return new Result(moved, Allocation.nextFluidCursor(strategy, start, next, moved, size), index, offer, fault,
                        List.copyOf(confirmed));
            }
        }
        return new Result(moved, Allocation.nextFluidCursor(strategy, start, next, moved, size), -1, 0, null,
                List.copyOf(confirmed));
    }

    public record Refund(int remaining, int uncertainOffer, RuntimeException fault) {}

    /** Keep refused fluid for a later local return, but isolate an ambiguous write rather than retrying it. */
    public static Refund refund(int balance, IntUnaryOperator simulate, IntUnaryOperator execute) {
        return refund(balance, simulate, execute, () -> {});
    }

    public static Refund refund(int balance, IntUnaryOperator simulate, IntUnaryOperator execute, Runnable beforeExecute) {
        if (balance <= 0) return new Refund(0, 0, null);
        int offer = TransferProbe.read(TransferProbe.Op.FLUID_REFUND_SIMULATION, () -> checked(simulate.applyAsInt(balance), balance), 0);
        if (offer == 0) return new Refund(balance, 0, null);
        try {
            beforeExecute.run();
        } catch (RuntimeException evidenceFault) {
            return new Refund(balance, 0, evidenceFault);
        }
        try {
            int accepted = checked(execute.applyAsInt(offer), offer);
            return new Refund(balance - accepted, 0, null);
        } catch (RuntimeException fault) {
            return new Refund(balance - offer, offer, fault);
        }
    }

    public static int allowance(int moduleLimit, int routerRemaining) {
        return Math.max(0, Math.min(moduleLimit, routerRemaining));
    }

    private static int checked(int actual, int offer) {
        if (actual < 0 || actual > offer) throw new IllegalStateException("Invalid fluid fill amount");
        return actual;
    }
}
