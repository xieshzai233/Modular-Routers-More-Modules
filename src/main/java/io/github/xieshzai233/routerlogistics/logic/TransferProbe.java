package io.github.xieshzai233.routerlogistics.logic;

import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.TimeUnit;
import java.util.function.Supplier;

import org.slf4j.LoggerFactory;

/** A read or simulation may fail without making any transfer outcome ambiguous. */
public final class TransferProbe {
    private static final org.slf4j.Logger LOGGER = LoggerFactory.getLogger(TransferProbe.class);
    private static final long INTERVAL = TimeUnit.SECONDS.toNanos(60);
    private static final ConcurrentHashMap<String, Long> LAST_REPORT = new ConcurrentHashMap<>();

    private TransferProbe() {}

    /** Use a constant operation description to bound the diagnostic map. Never wrap an EXECUTE call. */
    public static <T> T read(String operation, Supplier<T> probe, T unavailable) {
        try {
            return probe.get();
        } catch (RuntimeException failure) {
            long now = System.nanoTime();
            LAST_REPORT.compute(operation, (key, previous) -> {
                if (previous != null && now - previous < INTERVAL) return previous;
                LOGGER.warn("Skipping unavailable transfer probe: {}", operation, failure);
                return now;
            });
            return unavailable;
        }
    }
}
