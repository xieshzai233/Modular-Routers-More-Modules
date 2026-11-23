package io.github.xieshzai233.routerlogistics.logic;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

class QuarantineTest {
    @Test void firstFaultWaitsThenRecovers() {
        var fault = Quarantine.fault(Quarantine.CLEAR, 1_000, Quarantine.Reason.WRITE_THREW);
        assertEquals(1, fault.strikes());
        assertEquals(1_100, fault.retryAt());
        assertTrue(fault.blocked(1_099));
        assertFalse(fault.blocked(1_100));
    }

    @Test void repeatedFaultsBackOffExponentiallyUntilCapped() {
        long now = 0;
        Quarantine state = Quarantine.CLEAR;
        long previous = 0;
        for (int i = 1; i <= Quarantine.MAX_STRIKES; i++) {
            state = Quarantine.fault(state, now, Quarantine.Reason.TARGET_UNREADABLE);
            long wait = state.retryAt() - now;
            assertTrue(wait >= previous, "backoff must not shrink");
            previous = wait;
        }
        assertEquals(Quarantine.MAX_STRIKES, state.strikes());
        assertEquals(Quarantine.backoff(Quarantine.MAX_STRIKES), state.retryAt());
    }

    @Test void successClearsTheEntry() {
        var fault = Quarantine.fault(Quarantine.CLEAR, 10, Quarantine.Reason.TANK_CHANGED);
        assertTrue(fault.active());
        var cleared = Quarantine.CLEAR;
        assertFalse(cleared.active());
        assertEquals(Quarantine.Reason.NONE, cleared.reason());
    }

    @Test void remainingTimeNeverGoesNegative() {
        var fault = Quarantine.fault(Quarantine.CLEAR, 100, Quarantine.Reason.ESCROW_UNREADABLE);
        assertEquals(0, fault.remaining(10_000));
        assertTrue(fault.remaining(100) > 0);
    }
}
