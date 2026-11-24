package io.github.xieshzai233.routerlogistics.logic;

import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class SourceTransferTest {
    private static final int CAPACITY = 10_000;

    @Test void planConservesSourceAtRateCapacityAndSupplyLimits() {
        assertEquals(new SourceTransfer.Move(1_000, 4_000, 3_000), SourceTransfer.plan(5_000, CAPACITY, 2_000, CAPACITY, 1_000));
        assertEquals(new SourceTransfer.Move(10, 40, 10_000), SourceTransfer.plan(50, CAPACITY, 9_990, CAPACITY, 1_000));
        assertEquals(new SourceTransfer.Move(50, 0, 51), SourceTransfer.plan(50, CAPACITY, 1, CAPACITY, 1_000));
        assertNull(SourceTransfer.plan(0, CAPACITY, 2, CAPACITY, 1_000));
        assertNull(SourceTransfer.plan(8, CAPACITY, CAPACITY, CAPACITY, 1_000));
        assertNull(SourceTransfer.plan(8, CAPACITY, -1, CAPACITY, 1_000));
        assertNull(SourceTransfer.plan(CAPACITY + 1, CAPACITY, 0, CAPACITY, 1_000));
    }

    @Test void movesBothWaysWithoutChangingCombinedAmount() {
        var jar = new Jar(2_000);
        var buffer = new Jar(100);
        assertEquals(SourceTransfer.Result.MOVED, move(jar, buffer));
        assertEquals(1_000, jar.amount);
        assertEquals(1_100, buffer.amount);
        assertEquals(SourceTransfer.Result.MOVED, move(buffer, jar));
        assertEquals(2_000, jar.amount);
        assertEquals(100, buffer.amount);
    }

    @Test void changedReceiverBeforeCreditAllowsReversingOnlyTheKnownDebit() {
        var jar = new Jar(2_000);
        var buffer = new Jar(100);
        jar.onWrite = () -> buffer.present = false;
        assertEquals(SourceTransfer.Result.NO_MOVE, move(jar, buffer));
        assertEquals(2_000, jar.amount);
        assertEquals(100, buffer.amount);
    }

    @Test void ambiguousCreditDoesNotRefundOrReplay() {
        var jar = new Jar(2_000);
        var buffer = new Jar(100);
        buffer.onWrite = () -> { throw new IllegalStateException("callback threw after updating receiver"); };
        assertEquals(SourceTransfer.Result.UNCERTAIN, move(jar, buffer));
        assertEquals(1_000, jar.amount);
        assertEquals(1_100, buffer.amount);
    }

    private static SourceTransfer.Result move(Jar from, Jar to) {
        return SourceTransfer.execute(from, from.amount, to, to.amount,
                SourceTransfer.plan(from.amount, CAPACITY, to.amount, CAPACITY, 1_000));
    }

    private static final class Jar implements SourceTransfer.Port {
        int amount;
        boolean present = true;
        Runnable onWrite = () -> {};
        Jar(int amount) { this.amount = amount; }
        @Override public boolean at(int expected) { return present && expected == amount; }
        @Override public void set(int amount) { this.amount = amount; onWrite.run(); }
    }
}
