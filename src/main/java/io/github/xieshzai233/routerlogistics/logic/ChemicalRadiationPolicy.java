package io.github.xieshzai233.routerlogistics.logic;

import java.util.Collection;
import java.util.function.Predicate;

/** The per-module opt-in is separate from the filter and from the tanks' own acceptance rules. */
public final class ChemicalRadiationPolicy {
    private ChemicalRadiationPolicy() {}

    public static boolean allowsRadioactivity(boolean radioactive, boolean radiationSafetyAugment) {
        return !radioactive || radiationSafetyAugment;
    }

    public static <T> boolean allowsTransfer(Collection<T> samples, boolean whitelist, boolean radioactive,
                                            boolean radiationSafetyAugment, Predicate<T> matches) {
        return allowsRadioactivity(radioactive, radiationSafetyAugment)
                && SampleFilter.allows(samples, whitelist, matches);
    }
}
