package io.github.xieshzai233.routerlogistics.logic;

import static org.junit.jupiter.api.Assertions.*;

import java.util.List;
import java.util.OptionalLong;
import org.junit.jupiter.api.Test;

class LogisticsRulesTest {
    @Test void unavailableIsNotZero() {
        var condition = new InventoryCondition(InventoryCondition.Comparison.BELOW, 64);
        assertEquals(InventoryCondition.Outcome.UNAVAILABLE, condition.evaluate(OptionalLong.empty()));
        assertEquals(InventoryCondition.Outcome.MATCH, condition.evaluate(OptionalLong.of(0)));
        assertEquals(InventoryCondition.Outcome.NO_MATCH, condition.evaluate(OptionalLong.of(64)));
    }

    @Test void aChangedObservationRestartsTheDelay() {
        var timings = new ControlSequence.Timings(20, 10);
        var first = ControlSequence.evaluate(null, 1, timings, 0, InventoryCondition.Outcome.MATCH);
        var flipped = ControlSequence.evaluate(first.state(), 1, timings, 19, InventoryCondition.Outcome.NO_MATCH);
        assertEquals(20, flipped.state().remainingTicks());
        var fired = ControlSequence.evaluate(flipped.state(), 1, timings, 20, InventoryCondition.Outcome.NO_MATCH);
        assertEquals(ControlSequence.Branch.ON_NO_MATCH, fired.readyBranch());
        var cooldown = ControlSequence.complete(fired, timings);
        assertEquals(ControlSequence.Status.COOLDOWN,
                ControlSequence.evaluate(cooldown, 1, timings, 3, InventoryCondition.Outcome.MATCH).status());
    }

    @Test void unloadedTargetDiscardsAStaleBranch() {
        var timings = new ControlSequence.Timings(5, 10);
        var pending = ControlSequence.evaluate(null, 1, timings, 0, InventoryCondition.Outcome.MATCH);
        var missing = ControlSequence.evaluate(pending.state(), 1, timings, 5, InventoryCondition.Outcome.UNAVAILABLE);
        assertEquals(ControlSequence.Status.UNAVAILABLE, missing.status());
        assertNull(missing.readyBranch());
        assertNull(missing.state().pending());
    }

    @Test void fillsMinimumBeforeGivingSurplusToHigherPriority() {
        var targets = List.of(new Allocation.EnergyTarget(10, 80, 20, 50, 80),
                new Allocation.EnergyTarget(0, 80, 35, 80, 80));
        assertArrayEquals(new int[]{40, 35}, Allocation.energy(targets, 75, 0));
        assertArrayEquals(new int[]{20, 5}, Allocation.energy(targets, 25, 0));
    }

    @Test void weightedAllocationRedistributesUnusedCapacity() {
        var targets = List.of(new Allocation.FluidTarget(3, 20), new Allocation.FluidTarget(1, 100));
        assertArrayEquals(new int[]{20, 80}, Allocation.fluid(targets, 100, 0, Allocation.FluidStrategy.WEIGHTED));
        assertArrayEquals(new int[]{0, 100}, Allocation.fluid(targets, 100, 1, Allocation.FluidStrategy.ROUND_ROBIN));
    }
}
