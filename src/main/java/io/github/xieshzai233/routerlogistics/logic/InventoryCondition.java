package io.github.xieshzai233.routerlogistics.logic;

import java.util.Objects;
import java.util.OptionalLong;

/** An unavailable remote inventory is neither an empty inventory nor a false predicate. */
public record InventoryCondition(Comparison comparison, long threshold) {
    public InventoryCondition {
        Objects.requireNonNull(comparison);
        if (threshold < 0) throw new IllegalArgumentException("Negative inventory threshold");
    }

    public enum Comparison { BELOW, AT_MOST, EQUAL, AT_LEAST, ABOVE }
    public enum Outcome { MATCH, NO_MATCH, UNAVAILABLE }

    public Outcome evaluate(OptionalLong observation) {
        if (observation.isEmpty() || observation.getAsLong() < 0) return Outcome.UNAVAILABLE;
        long quantity = observation.getAsLong();
        boolean matched = switch (comparison) {
            case BELOW -> quantity < threshold;
            case AT_MOST -> quantity <= threshold;
            case EQUAL -> quantity == threshold;
            case AT_LEAST -> quantity >= threshold;
            case ABOVE -> quantity > threshold;
        };
        return matched ? Outcome.MATCH : Outcome.NO_MATCH;
    }
}
