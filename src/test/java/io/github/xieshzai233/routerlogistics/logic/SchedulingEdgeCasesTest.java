package io.github.xieshzai233.routerlogistics.logic;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;

import java.util.List;
import org.junit.jupiter.api.Test;

class SchedulingEdgeCasesTest {
    @Test void capacityAllocationPrefersActualAcceptanceAndRespectsBudget() {
        var targets = List.of(new Allocation.FluidTarget(9, 20), new Allocation.FluidTarget(1, 80),
                new Allocation.FluidTarget(4, 0));
        assertArrayEquals(new int[]{10, 40, 0}, Allocation.fluid(targets, 50, 0, Allocation.FluidStrategy.AVAILABLE_CAPACITY));
        assertArrayEquals(new int[]{20, 80, 0}, Allocation.fluid(targets, 400, 0, Allocation.FluidStrategy.AVAILABLE_CAPACITY));
    }

    @Test void equalPriorityUsesRotatedOrderWithoutBreakingCaps() {
        var targets = List.of(new Allocation.EnergyTarget(2, 80, 0, 60, 80),
                new Allocation.EnergyTarget(2, 20, 0, 90, 40));
        assertArrayEquals(new int[]{5, 20}, Allocation.energy(targets, 25, 1));
    }

}
