package io.github.xieshzai233.routerlogistics.logic;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;

import java.util.List;
import java.util.OptionalLong;
import org.junit.jupiter.api.Test;

class SchedulingEdgeCasesTest {
    @Test void configurationRevisionInvalidatesPendingObservations() {
        var timings = new ControlSequence.Timings(20, 40);
        var waiting = ControlSequence.evaluate(null, 7, timings, 0, InventoryCondition.Outcome.MATCH);
        var replacement = ControlSequence.evaluate(waiting.state(), 8, timings, 30, InventoryCondition.Outcome.MATCH);
        assertEquals(ControlSequence.Status.WAITING, replacement.status());
        assertEquals(20, replacement.state().remainingTicks());
    }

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

    @Test void exactThresholdIsInclusiveWhenRequested() {
        var condition = new InventoryCondition(InventoryCondition.Comparison.AT_LEAST, 10);
        assertEquals(InventoryCondition.Outcome.MATCH, condition.evaluate(OptionalLong.of(10)));
        assertEquals(InventoryCondition.Outcome.NO_MATCH, condition.evaluate(OptionalLong.of(9)));
    }
}
