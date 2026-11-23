package io.github.xieshzai233.routerlogistics.logic;

import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;
import org.junit.jupiter.api.Test;

/** The weighted planner must stay bounded when weights are extreme or capacity is large. */
class AllocationBoundTest {
    @Test void largeBudgetNeverExceedsAcceptanceOrBudget() {
        var targets = List.of(
                new Allocation.FluidTarget(1, 4_000), new Allocation.FluidTarget(1, 4_000),
                new Allocation.FluidTarget(1, 4_000), new Allocation.FluidTarget(1, 4_000),
                new Allocation.FluidTarget(1, 4_000), new Allocation.FluidTarget(1, 4_000),
                new Allocation.FluidTarget(1, 4_000), new Allocation.FluidTarget(1, 4_000));
        for (var strategy : List.of(Allocation.FluidStrategy.WEIGHTED, Allocation.FluidStrategy.AVAILABLE_CAPACITY)) {
            int[] plan = Allocation.fluid(targets, 4_000, 0, strategy);
            int total = 0;
            for (int index = 0; index < plan.length; index++) {
                assertTrue(plan[index] >= 0 && plan[index] <= targets.get(index).acceptance());
                total += plan[index];
            }
            assertTrue(total <= 4_000, strategy + " spent " + total);
        }
    }

    @Test void lopsidedWeightsStillFillSmallTargets() {
        var targets = List.of(new Allocation.FluidTarget(1_000_000, 10), new Allocation.FluidTarget(1, 60));
        int[] plan = Allocation.fluid(targets, 64, 0, Allocation.FluidStrategy.WEIGHTED);
        assertTrue(plan[0] <= 10 && plan[1] <= 60);
    }
}
