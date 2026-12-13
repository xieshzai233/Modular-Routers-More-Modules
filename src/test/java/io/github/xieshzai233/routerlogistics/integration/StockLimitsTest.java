package io.github.xieshzai233.routerlogistics.integration;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class StockLimitsTest {
    private final StockLimits rule = StockLimits.DEFAULT;

    @Test void startsStrictlyBelowMinimumAndContinuesAcrossIt() {
        assertEquals(0, rule.allowance(16, 8, false));
        assertEquals(8, rule.allowance(15, 8, false));
        assertEquals(8, rule.allowance(23, 8, true));
        assertEquals(0, rule.allowance(23, 8, false));
    }

    @Test void lastBatchDependsOnExactSwitch() {
        var normal = new StockLimits(16, 64, false);
        assertEquals(1, rule.allowance(63, 32, true));
        assertEquals(32, normal.allowance(63, 32, true));
        assertEquals(0, rule.allowance(64, 32, true));
        assertEquals(0, normal.allowance(95, 32, true));
    }

    @Test void zeroAndEqualThresholds() {
        assertEquals(0, new StockLimits(0, 64, true).allowance(0, 4, false));
        assertEquals(1, new StockLimits(8, 8, true).allowance(7, 4, false));
        assertEquals(0, new StockLimits(8, 8, true).allowance(8, 4, true));
    }

    @Test void rejectsInvalidValuesAndClampsButtonSteps() {
        assertThrows(IllegalArgumentException.class, () -> new StockLimits(-1, 1, true));
        assertThrows(IllegalArgumentException.class, () -> new StockLimits(4, 3, true));
        assertThrows(IllegalArgumentException.class, () -> new StockLimits(0, StockLimits.MAX + 1, true));
        assertEquals(64, rule.adjust(true, 64).low());
        assertEquals(16, rule.adjust(false, -64).high());
        assertEquals(0, rule.adjust(true, -64).low());
        assertEquals(StockLimits.MAX, rule.adjust(false, Integer.MAX_VALUE).high());
    }
}
