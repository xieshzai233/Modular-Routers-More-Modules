package io.github.xieshzai233.routerlogistics.logic;

import static org.junit.jupiter.api.Assertions.*;

import java.util.List;
import org.junit.jupiter.api.Test;

class LogisticsRulesTest {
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
