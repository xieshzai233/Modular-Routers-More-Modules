package io.github.xieshzai233.routerlogistics.logic;

import static org.junit.jupiter.api.Assertions.*;

import java.util.concurrent.atomic.AtomicInteger;
import java.util.function.Function;
import java.util.function.ToLongFunction;

import org.junit.jupiter.api.Test;

class TransferSettlementTest {
    private record Batch(String kind, long amount) {}
    private static final Batch REQUEST = new Batch("resource", 250);

    private static TransferSettlement.Result<Batch> move(Function<Batch, Batch> drain, ToLongFunction<Batch> deliver,
                                                         ToLongFunction<Batch> refund) {
        return TransferSettlement.move(REQUEST, Batch::amount, (a, b) -> a.kind().equals(b.kind()),
                drain, deliver, refund, (stack, amount) -> new Batch(stack.kind(), amount));
    }

    @Test void shortDrainOnlyDeliversActualAmount() {
        var result = move(s -> new Batch(s.kind(), 100), Batch::amount, s -> fail("unexpected refund"));
        assertEquals(100, result.extracted());
        assertEquals(100, result.delivered());
        assertNull(result.pending());
    }

    @Test void writeBeforePartialAndAfterThrowDoNotReportSuccessOrRefund() {
        for (int written : new int[]{0, 40, 100}) {
            var target = new AtomicInteger();
            var result = move(s -> new Batch(s.kind(), 100), s -> {
                target.addAndGet(written);
                throw new IllegalStateException("insertion failed");
            }, s -> fail("unsafe refund"));
            assertEquals(written, target.get());
            assertEquals(100, result.extracted());
            assertEquals(0, result.delivered());
            assertEquals(100, result.quotaCharge());
            assertEquals(TransferSettlement.Stage.DELIVERY_UNKNOWN, result.pending().stage());
            assertEquals(100, result.pending().amount());
        }
    }

    @Test void invalidDeliveryCountsAreUnknownNeverSuccess() {
        for (int reported : new int[]{-1, 251}) {
            var result = move(Function.identity(), s -> reported, s -> fail("unsafe refund"));
            assertEquals(0, result.delivered());
            assertEquals(250, result.pending().amount());
            assertNotNull(result.fault());
        }
    }

    @Test void unknownDrainDoesNotWriteToDestination() {
        var result = move(s -> { throw new IllegalStateException("drain failed"); },
                s -> fail("must not fill after an unknown drain"), s -> fail("unsafe refund"));
        assertEquals(0, result.extracted());
        assertEquals(250, result.pending().amount());
        assertEquals(TransferSettlement.Stage.DRAIN_UNKNOWN, result.pending().stage());
        var invalid = move(s -> new Batch("wrong resource", 251), s -> fail("invalid drain"), s -> fail("unsafe refund"));
        assertEquals(TransferSettlement.Stage.DRAIN_UNKNOWN, invalid.pending().stage());
        assertEquals(REQUEST, invalid.request());
        assertEquals(new Batch("wrong resource", 251), invalid.observedDrain());
        assertEquals(0, invalid.quotaCharge());
    }

    @Test void partialDeliveryAndPartialRefundPreserveKnownBalance() {
        var result = move(Function.identity(), s -> 80, s -> 30);
        assertEquals(250, result.extracted());
        assertEquals(80, result.delivered());
        assertEquals(30, result.refunded());
        assertEquals(140, result.pending().amount());
        assertEquals(140, result.pending().sample().amount());
        assertEquals(80, result.quotaCharge());
        assertEquals(TransferSettlement.Stage.REFUND_REFUSED, result.pending().stage());
    }

    @Test void unknownRefundPreservesOnlyEarlierConfirmedDelivery() {
        var result = move(Function.identity(), s -> 80, s -> { throw new IllegalStateException("refund failed"); });
        assertEquals(80, result.delivered());
        assertEquals(0, result.refunded());
        assertEquals(170, result.pending().amount());
        assertEquals(TransferSettlement.Stage.REFUND_UNKNOWN, result.pending().stage());
    }

    @Test void unknownDeliveryUsesTheSharedBonusWithoutBecomingSuccess() {
        var first = move(Function.identity(), s -> { throw new IllegalStateException("target wrote before throwing"); },
                s -> fail("must not refund"));
        int base = 150;
        int bonus = 100;
        int used = ChemicalRates.bonusUsed(base, (int) first.quotaCharge());
        assertEquals(0, first.delivered());
        assertEquals(100, used);
        assertEquals(base, ChemicalRates.allowance(base, bonus - used));
    }

    @Test void completeRefundAndCompleteDeliveryBothBalance() {
        var rejected = move(Function.identity(), s -> 0, Batch::amount);
        assertEquals(250, rejected.refunded());
        assertEquals(0, rejected.delivered());
        assertNull(rejected.pending());
        var delivered = move(Function.identity(), Batch::amount, s -> fail("unexpected refund"));
        assertEquals(250, delivered.delivered());
        assertNull(delivered.pending());
    }
}
