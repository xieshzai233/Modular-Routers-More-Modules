package io.github.xieshzai233.routerlogistics.logic;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;

import java.util.List;
import java.util.concurrent.atomic.AtomicInteger;
import org.junit.jupiter.api.Test;

class FluidDistributionTest {
    @Test void aFailedSimulationDoesNotWriteOrBlockAnotherTarget() {
        var healthy = new AtomicInteger();
        var result = FluidPass.distribute(List.of(
                new FluidPass.Target(1, amount -> { throw new IllegalStateException("Unavailable"); },
                        amount -> { throw new AssertionError("Failed probe must not write"); }),
                new FluidPass.Target(1, amount -> amount, healthy::addAndGet)),
                FluidPass.allowance(100, 40), 0, Allocation.FluidStrategy.ROUND_ROBIN);
        assertEquals(40, result.moved());
        assertEquals(40, healthy.get());
        assertEquals(0, result.uncertainOffer());
        assertNull(result.fault());
        assertEquals(0, FluidPass.allowance(100, 0));
    }

    @Test void partialInsertionCountsOnlyConfirmedVolume() {
        var tank = new AtomicInteger();
        var target = new FluidPass.Target(1, amount -> amount, amount -> tank.addAndGet(Math.min(19, amount)));
        var result = FluidPass.distribute(List.of(target), 80, 0, Allocation.FluidStrategy.ROUND_ROBIN);
        assertEquals(19, result.moved());
        assertEquals(19, tank.get());
        assertEquals(-1, result.uncertainTarget());
        assertNull(result.fault());
    }

    @Test void failureAfterAnInsertStopsRemainingTargetsAndPreservesConfirmedProgress() {
        var first = new AtomicInteger();
        var uncertain = new AtomicInteger();
        var untouched = new AtomicInteger();
        var result = FluidPass.distribute(List.of(
                new FluidPass.Target(1, amount -> amount, amount -> first.addAndGet(amount)),
                new FluidPass.Target(1, amount -> amount, amount -> {
                    uncertain.addAndGet(23);
                    throw new IllegalStateException("Interrupted after accepting fluid");
                }),
                new FluidPass.Target(1, amount -> amount, amount -> untouched.addAndGet(amount))),
                90, 0, Allocation.FluidStrategy.WEIGHTED);
        assertEquals(1, result.uncertainTarget());
        assertEquals(30, result.uncertainOffer());
        assertEquals(30, result.moved());
        assertEquals(30, first.get());
        assertEquals(23, uncertain.get());
        assertEquals(0, untouched.get());
        assertNotNull(result.fault());
    }
}
