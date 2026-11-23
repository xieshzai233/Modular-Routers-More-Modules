package io.github.xieshzai233.routerlogistics.logic;

/**
 * Per-module (or per-target) fault quarantine: retry soon after a hiccup, then back off,
 * instead of bricking the module until a human runs a command.
 */
public record Quarantine(int strikes, long retryAt, Reason reason) {
    public enum Reason { NONE, TARGET_UNREADABLE, WRITE_THREW, TANK_CHANGED, ESCROW_UNREADABLE }

    private static final long[] BACKOFF_TICKS = {100, 400, 1_200, 2_400, 6_000};
    public static final int MAX_STRIKES = 5;
    public static final Quarantine CLEAR = new Quarantine(0, 0, Reason.NONE);

    public Quarantine {
        if (strikes < 0 || strikes > MAX_STRIKES) throw new IllegalArgumentException("Strike count out of range");
        if (retryAt < 0) throw new IllegalArgumentException("Negative retry time");
        if ((strikes == 0) != (reason == Reason.NONE)) throw new IllegalArgumentException("Reason must match strike count");
    }

    public static long backoff(int strikes) {
        return BACKOFF_TICKS[Math.min(Math.max(strikes, 1), BACKOFF_TICKS.length) - 1];
    }

    public static Quarantine fault(Quarantine previous, long now, Reason reason) {
        if (reason == Reason.NONE) throw new IllegalArgumentException("A fault needs a reason");
        int strikes = Math.min(MAX_STRIKES, previous.strikes() + 1);
        return new Quarantine(strikes, now + backoff(strikes), reason);
    }

    /** True while the target or module should be skipped. */
    public boolean blocked(long now) {
        return strikes > 0 && now < retryAt;
    }

    public boolean active() {
        return strikes > 0;
    }

    public long remaining(long now) {
        return Math.max(0, retryAt - now);
    }
}
