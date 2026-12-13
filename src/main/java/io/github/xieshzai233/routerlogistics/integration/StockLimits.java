package io.github.xieshzai233.routerlogistics.integration;

/** One refill cycle starts strictly below low and ends at or above high. */
public record StockLimits(int low, int high, boolean exact) {
    public static final int MAX = 1_000_000;
    public static final StockLimits DEFAULT = new StockLimits(16, 64, true);

    public StockLimits {
        if (low < 0 || low > high || high > MAX) throw new IllegalArgumentException("Invalid stock limits");
    }

    public int allowance(int stock, int batch, boolean filling) {
        if (stock >= high || (!filling && stock >= low)) return 0;
        return exact ? Math.min(batch, high - stock) : batch;
    }

    public StockLimits adjust(boolean minimum, int delta) {
        return minimum ? new StockLimits(Math.clamp((long) low + delta, 0, high), high, exact)
                : new StockLimits(low, Math.clamp((long) high + delta, low, MAX), exact);
    }
}
