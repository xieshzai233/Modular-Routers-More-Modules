package io.github.xieshzai233.routerlogistics.integration;

import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class RefillCyclesTest {
    private final RefillCycles<String> cycles = new RefillCycles<>();

    @Test void usesActualTransferAndIsolatesItems() {
        assertEquals(2, cycles.transfer("box", "iron", StockLimits.DEFAULT, 15, 64, n -> 2));
        assertEquals(0, cycles.transfer("box", "gold", StockLimits.DEFAULT, 17, 64, n -> fail()));
        assertEquals(47, cycles.transfer("box", "iron", StockLimits.DEFAULT, 17, 64, n -> n));
        assertEquals(0, cycles.transfer("box", "iron", StockLimits.DEFAULT, 63, 64, n -> fail()));
    }

    @Test void changingTargetDoesNotContinueAnOldCycle() {
        assertEquals(8, cycles.transfer("near", "iron", StockLimits.DEFAULT, 10, 8, n -> n));
        assertEquals(0, cycles.transfer("far", "iron", StockLimits.DEFAULT, 18, 8, n -> fail()));
    }

    @Test void overshootEndsTheCycleEvenIfStockDropsBeforeTheNextTick() {
        var rule = new StockLimits(16, 64, false);
        assertEquals(64, cycles.transfer("box", "iron", rule, 15, 64, n -> n));
        assertEquals(0, cycles.transfer("box", "iron", rule, 60, 64, n -> fail()));
    }
}
