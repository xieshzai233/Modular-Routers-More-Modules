package io.github.xieshzai233.routerlogistics.logic;

import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.TimeUnit;
import java.util.function.Supplier;

import org.slf4j.LoggerFactory;

/** A read or simulation may fail without making any transfer outcome ambiguous. */
public final class TransferProbe {
    private static final org.slf4j.Logger LOGGER = LoggerFactory.getLogger(TransferProbe.class);
    private static final long INTERVAL = TimeUnit.SECONDS.toNanos(60);
    private static final ConcurrentHashMap<Op, Long> LAST_REPORT = new ConcurrentHashMap<>();

    /** Every probe site has a fixed name, so the rate-limit map can never grow past this enum. */
    public enum Op {
        CHEMICAL_FILTER_SAMPLE("chemical filter sample"),
        CHEMICAL_FILTER_DROPPER("chemical filter ghost dropper"),
        CHEMICAL_MODULE_BINDING("chemical module binding"),
        INSTALLED_CHEMICAL_TANK("installed chemical tank"),
        STAGED_CHEMICAL_TANK("staged chemical tank"),
        CHEMICAL_BOUND_TARGET("chemical module bound target"),
        CHEMICAL_TANK_COUNT("chemical tank count"),
        CHEMICAL_EXTRACTION_SIMULATION("chemical extraction simulation"),
        CHEMICAL_INSERTION_SIMULATION("chemical insertion simulation"),
        FLUID_MK3_BUFFER("Fluid Mk3 buffer capability"),
        FLUID_MK3_TARGET("Fluid Mk3 bound capability"),
        FLUID_MK3_REGULATION("Fluid Mk3 regulation"),
        FLUID_REMAINDER_DECODING("fluid remainder decoding"),
        REFUND_BUFFER("refund buffer"),
        FLUID_TRANSFER_SIMULATION("fluid transfer simulation"),
        RETURN_BALANCE_ENCODING("return balance encoding"),
        FLUID_BINDING("fluid binding"),
        DISTRIBUTOR_BUFFER("distributor buffer"),
        DISTRIBUTOR_TARGET("distributor target"),
        WORLD_FLUID_PREFLIGHT("world fluid preflight"),
        FLUID_FILL_SIMULATION("fluid fill simulation"),
        FLUID_REFUND_SIMULATION("fluid refund simulation"),
        PLAYER_POWER_CURIOS("player power curios inventory"),
        PLAYER_POWER_ITEM("player power item capability or simulation");

        private final String description;
        Op(String description) { this.description = description; }
        @Override public String toString() { return description; }
    }

    private TransferProbe() {}

    /** Never wrap an EXECUTE call. */
    public static <T> T read(Op operation, Supplier<T> probe, T unavailable) {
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
