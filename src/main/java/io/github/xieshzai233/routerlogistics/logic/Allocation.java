package io.github.xieshzai233.routerlogistics.logic;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

/** Pure policies: limits are already capped by simulated acceptance; plans never mutate a handler. */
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
        // Each pass either fills an entire target or spends all but at most one unit per target,
        // so bounding the passes keeps the work linear instead of proportional to the budget.
        for (int pass = 0; pass <= targets.size() && budget > 0; pass++) {
            List<Integer> active = new ArrayList<>(order);
            active.removeIf(i -> allocation[i] >= targets.get(i).acceptance());
            long totalWeight = 0;
            for (int index : active) totalWeight += weight(targets.get(index), strategy);
            if (totalWeight == 0) break;
            long[] remainders = new long[targets.size()];
            int spent = 0;
            for (int index : active) {
                long scaled = (long) budget * weight(targets.get(index), strategy);
                int grant = Math.min((int) (scaled / totalWeight), targets.get(index).acceptance() - allocation[index]);
                allocation[index] += grant;
                spent += grant;
                remainders[index] = scaled % totalWeight;
            }
            budget -= spent;
            if (budget == 0) break;
            List<Integer> byRemainder = new ArrayList<>(active);
            byRemainder.sort(Comparator.comparingLong((Integer i) -> remainders[i]).reversed());
            for (int index : byRemainder) {
                if (budget == 0) break;
                if (allocation[index] < targets.get(index).acceptance()) {
                    allocation[index]++;
                    budget--;
                }
            }
        }
        return allocation;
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
