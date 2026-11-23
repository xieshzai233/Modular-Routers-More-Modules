package io.github.xieshzai233.routerlogistics.logic;

import static org.junit.jupiter.api.Assertions.*;

import org.junit.jupiter.api.Test;

class FairAllocationTest {
    @Test void weightedSingleUnitPassesHonorLongRunTwoToOneShare() {
        var targets = java.util.List.of(new Allocation.FluidTarget(2, 100), new Allocation.FluidTarget(1, 100));
        long[] carry = new long[2];
        int cursor = 0;
        int[] total = new int[2];
        for (int pass = 0; pass < 6; pass++) {
            int[] allocation = Allocation.fluidFair(targets, 1, cursor, Allocation.FluidStrategy.WEIGHTED, carry);
            total[0] += allocation[0];
            total[1] += allocation[1];
            cursor = Allocation.nextFluidCursor(Allocation.FluidStrategy.WEIGHTED, cursor, cursor, 1, targets.size());
        }
        assertArrayEquals(new int[]{4, 2}, total);
        assertEquals(0, carry[0] + carry[1]);
    }

    @Test void inactiveTargetDoesNotReceiveBudgetAndActiveTieRotates() {
        var targets = java.util.List.of(new Allocation.FluidTarget(9, 0),
                new Allocation.FluidTarget(1, 20), new Allocation.FluidTarget(1, 20));
        long[] carry = new long[3];
        int cursor = 0;
        int[] total = new int[3];
        for (int pass = 0; pass < 8; pass++) {
            int[] allocation = Allocation.fluidFair(targets, 1, cursor, Allocation.FluidStrategy.WEIGHTED, carry);
            for (int i = 0; i < total.length; i++) total[i] += allocation[i];
            cursor = (cursor + 1) % targets.size();
        }
        assertArrayEquals(new int[]{0, 4, 4}, total);
    }

    @Test void saturatedTargetRedistributesInBoundedPasses() {
        var targets = java.util.List.of(new Allocation.FluidTarget(2, 1), new Allocation.FluidTarget(1, 1_000));
        var plan = Allocation.fluidFair(targets, 1_000_000, 0, Allocation.FluidStrategy.WEIGHTED, new long[2]);
        assertArrayEquals(new int[]{1, 1_000}, plan);
        assertTrue(plan[0] <= targets.get(0).acceptance());
        assertTrue(plan[1] <= targets.get(1).acceptance());
    }
}
