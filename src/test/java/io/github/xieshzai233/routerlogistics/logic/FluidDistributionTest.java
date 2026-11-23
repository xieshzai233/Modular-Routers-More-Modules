package io.github.xieshzai233.routerlogistics.logic;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;

import java.util.List;
import java.util.concurrent.atomic.AtomicInteger;
import org.junit.jupiter.api.Test;

class FluidDistributionTest {
    @Test void preflightUsesTheActualStrategyAndNeverExecutes() {
        var targets = List.of(
                new FluidPass.Target(1, amount -> 1, amount -> { throw new AssertionError("preflight wrote fluid"); }),
                new FluidPass.Target(1, amount -> 24, amount -> { throw new AssertionError("preflight wrote fluid"); }));
        assertEquals(1, FluidPass.plannedAmount(targets, 250, 0, Allocation.FluidStrategy.ROUND_ROBIN));
        assertEquals(24, FluidPass.plannedAmount(targets, 250, 1, Allocation.FluidStrategy.ROUND_ROBIN));
        assertEquals(25, FluidPass.plannedAmount(targets, 250, 0, Allocation.FluidStrategy.WEIGHTED));
        assertEquals(25, FluidPass.plannedAmount(targets, 250, 0, Allocation.FluidStrategy.AVAILABLE_CAPACITY));
    }

    @Test void localReturnKeepsOnlyWhatTheBufferDidNotAccept() {
        var buffer = new AtomicInteger();
        var partial = FluidPass.refund(100, amount -> 40, offer -> {
            assertEquals(40, offer);
            return buffer.addAndGet(30);
        });
        assertEquals(70, partial.remaining());
        assertEquals(0, partial.uncertainOffer());
        var complete = FluidPass.refund(partial.remaining(), amount -> amount, amount -> {
            buffer.addAndGet(amount);
            return amount;
        });
        assertEquals(0, complete.remaining());
        assertEquals(100, buffer.get());
    }

    @Test void localReturnNeverRetriesAnAmbiguousWrite() {
        var result = FluidPass.refund(100, amount -> 60, offer -> { throw new IllegalStateException("write failed"); });
        assertEquals(40, result.remaining());
        assertEquals(60, result.uncertainOffer());
        assertNotNull(result.fault());
        var noRoom = FluidPass.refund(result.remaining(), amount -> 0,
                offer -> { throw new AssertionError("a full tank must not be written"); });
        assertEquals(40, noRoom.remaining());
        assertEquals(0, noRoom.uncertainOffer());
        var badCount = FluidPass.refund(100, amount -> 60, offer -> offer + 1);
        assertEquals(40, badCount.remaining());
        assertEquals(60, badCount.uncertainOffer());
    }
    @Test void residualUnitsRotateForBothProportionalStrategies() {
        for (var strategy : List.of(Allocation.FluidStrategy.WEIGHTED, Allocation.FluidStrategy.AVAILABLE_CAPACITY)) {
            var a = new AtomicInteger();
            var b = new AtomicInteger();
            var targets = List.of(
                    new FluidPass.Target(1, amount -> amount, amount -> { a.addAndGet(amount); return amount; }),
                    new FluidPass.Target(1, amount -> amount, amount -> { b.addAndGet(amount); return amount; }));
            int cursor = 0;
            for (int pass = 0; pass < 8; pass++) {
                cursor = FluidPass.distribute(targets, 3, cursor, strategy).nextTarget();
            }
            assertEquals(12, a.get(), strategy.name());
            assertEquals(12, b.get(), strategy.name());
        }
    }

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
        assertEquals(List.of(0), result.confirmedTargets());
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
        assertEquals(List.of(0), result.confirmedTargets());
        assertEquals(30, result.uncertainOffer());
        assertEquals(30, result.moved());
        int charge = result.moved() + result.uncertainOffer();
        assertEquals(30, FluidPass.allowance(90, 90 - charge));
        assertEquals(30, first.get());
        assertEquals(23, uncertain.get());
        assertEquals(0, untouched.get());
        assertNotNull(result.fault());
    }
}
