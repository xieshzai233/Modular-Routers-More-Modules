package io.github.xieshzai233.routerlogistics.logic;

import static org.junit.jupiter.api.Assertions.*;

import org.junit.jupiter.api.Test;

class PlayerPowerTransferTest {
    @Test void deliveryIsCappedByRealDebitAndKnownRejectionIsRefunded() {
        var result = PlayerPowerTransfer.settle(100, n -> 40, n -> {
            assertEquals(40, n);
            return 25;
        }, n -> {
            assertEquals(15, n);
            return n;
        });
        assertEquals(25, result.delivered());
        assertEquals(15, result.refunded());
        assertEquals(25, PlayerPowerTransfer.used(100, result));
        assertNull(result.pending());
    }

    @Test void unknownDeliveryNeverRefundsOrReplays() {
        var result = PlayerPowerTransfer.settle(100, n -> n, n -> n + 1, n -> fail("ambiguous write refunded"));
        assertEquals(TransferSettlement.Stage.DELIVERY_UNKNOWN, result.pending().stage());
        assertEquals(100, PlayerPowerTransfer.used(100, result));
        assertEquals(0, result.delivered());
    }

    @Test void unknownDebitCannotFundCharging() {
        var result = PlayerPowerTransfer.settle(100, n -> { throw new IllegalStateException(); },
                n -> fail("unconfirmed debit funded charging"), n -> fail("unconfirmed debit refunded"));
        assertEquals(TransferSettlement.Stage.DRAIN_UNKNOWN, result.pending().stage());
        assertEquals(100, PlayerPowerTransfer.used(100, result));
    }

    @Test void speedUpgradesRaiseTheSharedBatchWithoutOverflow() {
        assertEquals(100, PlayerPowerTransfer.batchLimit(100, 0));
        assertEquals(100, PlayerPowerTransfer.batchLimit(100, 2));
        assertEquals(200, PlayerPowerTransfer.batchLimit(100, 3));
        assertEquals(300, PlayerPowerTransfer.batchLimit(100, 6));
        assertEquals(400, PlayerPowerTransfer.batchLimit(100, 9));
        assertEquals(400, PlayerPowerTransfer.batchLimit(100, 99));
        assertEquals(Integer.MAX_VALUE, PlayerPowerTransfer.batchLimit(Integer.MAX_VALUE, 9));
        assertEquals(0, PlayerPowerTransfer.batchLimit(0, 9));
    }

    @Test void boostedBatchDoesNotAssumeTheBufferCanPay() {
        var remaining = new java.util.concurrent.atomic.AtomicInteger(135);
        var result = PlayerPowerTransfer.settle(400, request -> PlayerPowerTransfer.inBufferBatches(request, 100, offer -> {
            assertTrue(offer > 0 && offer <= 100);
            int paid = Math.min(offer, remaining.get());
            remaining.addAndGet(-paid);
            return paid;
        }), offered -> {
            assertEquals(135, offered);
            return offered;
        }, unused -> fail("fully accepted batch refunded"));
        assertEquals(0, remaining.get());
        assertEquals(135, result.delivered());
        assertEquals(135, PlayerPowerTransfer.used(400, result));
    }

    @Test void budgetIsSharedByEveryReservationAndResetNextTick() {
        var budget = new PlayerPowerTransfer.Budget();
        assertEquals(80, budget.reserve(2, 100, 80));
        assertEquals(20, budget.reserve(2, 100, 80));
        assertEquals(0, budget.reserve(2, 100, 99));
        budget.release(7);
        assertEquals(7, budget.reserve(2, 100, 99));
        assertEquals(99, budget.reserve(3, 100, 99));
    }
}
