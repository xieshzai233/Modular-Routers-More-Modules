package io.github.xieshzai233.routerlogistics.logic;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

/**
 * Pure policies: limits are already capped by simulated acceptance; plans never mutate a handler.
 * Since 0.5.0 only {@link #cyclicIndex} and {@link #nextFluidCursor} are reached at runtime; the energy and
 * proportional fluid planners are kept, unwired, for a possible return of weighted distribution.
 */
public final class Allocation {
    private Allocation() {}

    public enum FluidStrategy { ROUND_ROBIN, WEIGHTED, AVAILABLE_CAPACITY }

    public record EnergyTarget(int priority, int quota, int minimum, int demand, int acceptance) {
        public EnergyTarget {
            if (quota < 0 || minimum < 0 || demand < 0 || acceptance < 0 || minimum > quota) {
                throw new IllegalArgumentException("Invalid energy target limits");
            }
        }

        int limit() { return Math.min(quota, Math.min(demand, acceptance)); }
    }

    public record FluidTarget(int weight, int acceptance) {
        public FluidTarget {
            if (weight <= 0 || acceptance < 0) throw new IllegalArgumentException("Invalid fluid target limits");
        }
    }

    public static int[] energy(List<EnergyTarget> targets, int budget, int cursor) {
        if (budget < 0) throw new IllegalArgumentException("Negative budget");
        int[] allocation = new int[targets.size()];
        List<Integer> order = order(targets.size(), cursor);
        // Sort is stable: equally ranked targets keep their rotated order.
        order.sort(Comparator.comparingInt((Integer i) -> targets.get(i).priority()).reversed());
        for (int index : order) {
            EnergyTarget target = targets.get(index);
            int grant = Math.min(budget, Math.min(target.minimum(), target.limit()));
            allocation[index] = grant;
            budget -= grant;
        }
        for (int index : order) {
            int grant = Math.min(budget, targets.get(index).limit() - allocation[index]);
            allocation[index] += grant;
            budget -= grant;
        }
        return allocation;
    }

    public static int[] fluid(List<FluidTarget> targets, int budget, int cursor, FluidStrategy strategy) {
        if (budget < 0) throw new IllegalArgumentException("Negative budget");
        int[] allocation = new int[targets.size()];
        List<Integer> order = order(targets.size(), cursor);
        if (strategy == FluidStrategy.ROUND_ROBIN) {
            for (int index : order) {
                int grant = Math.min(budget, targets.get(index).acceptance());
                if (grant > 0) {
                    allocation[index] = grant;
                    break;
                }
            }
            return allocation;
        }
        proportional(targets, budget, order, strategy, new long[targets.size()], allocation);
        return allocation;
    }

    /** Proportional allocation with persisted integer service debt, O(targets²), independent of budget size. */
    public static int[] fluidFair(List<FluidTarget> targets, int budget, int cursor, FluidStrategy strategy, long[] carry) {
        if (strategy == FluidStrategy.ROUND_ROBIN) return fluid(targets, budget, cursor, strategy);
        if (budget < 0 || carry.length != targets.size()) throw new IllegalArgumentException("Invalid fair-allocation input");
        int[] allocation = new int[targets.size()];
        proportional(targets, budget, order(targets.size(), cursor), strategy, carry, allocation);
        return allocation;
    }

    private static void proportional(List<FluidTarget> targets, int budget, List<Integer> order,
                                    FluidStrategy strategy, long[] carry, int[] allocation) {
        int remaining = budget;
        for (int pass = 0; pass <= targets.size() && remaining > 0; pass++) {
            List<Integer> active = new ArrayList<>(order);
            active.removeIf(i -> allocation[i] >= targets.get(i).acceptance());
            if (active.isEmpty()) break;
            normalizeCarry(carry, active);
            long totalWeight = 0;
            for (int index : active) totalWeight += weight(targets.get(index), strategy);
            if (totalWeight <= 0) break;

            long[] remainders = new long[targets.size()];
            int[] grants = new int[targets.size()];
            int baseSpent = 0;
            boolean capacityShortfall = false;
            for (int index : active) {
                FluidTarget target = targets.get(index);
                long scaled = (long) remaining * weight(target, strategy);
                int ideal = (int) (scaled / totalWeight);
                int room = target.acceptance() - allocation[index];
                grants[index] = Math.min(ideal, room);
                capacityShortfall |= ideal > room;
                remainders[index] = scaled % totalWeight + carry[index];
                baseSpent += grants[index];
            }
            int left = remaining - baseSpent;
            var byRemainder = new ArrayList<>(active);
            byRemainder.sort(Comparator.<Integer>comparingLong(i -> remainders[i]).reversed()
                    .thenComparingInt(i -> rotationRank(order, i)));
            boolean[] saturated = new boolean[targets.size()];
            for (int index : active) {
                int room = targets.get(index).acceptance() - allocation[index];
                if (grants[index] >= room) saturated[index] = true;
            }
            // The ordinary largest-remainder tail is fewer than target count. If a port saturates,
            // repeat the proportional pass over the remaining active ports instead of scanning mB.
            for (int index : byRemainder) {
                if (left == 0) break;
                if (saturated[index]) continue;
                grants[index]++;
                left--;
                if (grants[index] >= targets.get(index).acceptance() - allocation[index]) saturated[index] = true;
            }
            int spent = 0;
            for (int index : active) {
                int grant = grants[index];
                allocation[index] += grant;
                spent += grant;
                long scaled = (long) remaining * weight(targets.get(index), strategy);
                carry[index] = capacityShortfall || left > 0 ? 0 : carry[index] + scaled - (long) grant * totalWeight;
            }
            remaining -= spent;
            if (spent == 0) break;
            if (left > 0 && active.stream().noneMatch(i -> !saturated[i])) break;
        }
    }

    private static int rotationRank(List<Integer> order, int index) {
        int rank = order.indexOf(index);
        return rank < 0 ? Integer.MAX_VALUE : rank;
    }

    private static void normalizeCarry(long[] carry, List<Integer> active) {
        boolean[] included = new boolean[carry.length];
        long sum = 0;
        for (int index : active) { included[index] = true; carry[index] = Math.clamp(carry[index], -32_000_000_000L, 32_000_000_000L); sum += carry[index]; }
        for (int i = 0; i < carry.length; i++) if (!included[i]) carry[i] = 0;
        long mean = Math.floorDiv(sum, active.size());
        for (int index : active) carry[index] -= mean;
        long residual = 0;
        for (int index : active) residual += carry[index];
        int direction = residual > 0 ? -1 : 1;
        long fixes = Math.abs(residual);
        for (int i = 0; i < fixes; i++) {
            int index = active.get(i % active.size());
            carry[index] += direction;
        }
    }


    /** Rotation for remainder ties; execution order alone would stay on the same start when all ports write. */
    public static int nextFluidCursor(FluidStrategy strategy, int start, int afterLastWrite, int moved, int size) {
        if (size <= 0 || moved <= 0) return start;
        return strategy == FluidStrategy.ROUND_ROBIN ? afterLastWrite : (Math.floorMod(start, size) + 1) % size;
    }

    public static int cyclicIndex(int start, int offset, int size) {
        return (int) Math.floorMod((long) start + offset, size);
    }

    private static int weight(FluidTarget target, FluidStrategy strategy) {
        return switch (strategy) {
            case WEIGHTED -> target.weight();
            case AVAILABLE_CAPACITY -> target.acceptance();
            case ROUND_ROBIN -> throw new IllegalArgumentException("Round robin does not use weights");
        };
    }

    private static List<Integer> order(int size, int cursor) {
        List<Integer> order = new ArrayList<>(size);
        if (size == 0) return order;
        int index = Math.floorMod(cursor, size);
        for (int i = 0; i < size; i++) {
            order.add(index);
            if (++index == size) index = 0;
        }
        return order;
    }
}
