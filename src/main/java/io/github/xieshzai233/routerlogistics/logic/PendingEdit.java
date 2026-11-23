package io.github.xieshzai233.routerlogistics.logic;

/** Debounce edits while typing, but synchronously enqueue a save before the caller navigates away. */
public final class PendingEdit {
    private int ticks;

    public void edited() { ticks = 4; }

    public void tick(Runnable send) {
        if (ticks > 0 && --ticks == 0) send.run();
    }

    public void flush(Runnable send) {
        if (ticks == 0) return;
        ticks = 0;
        send.run();
    }
}
