package io.github.xieshzai233.routerlogistics.logic;

import java.util.Collection;
import java.util.function.Predicate;

/** Empty allow-lists remain closed, including during filter editing. */
public final class SampleFilter {
    private SampleFilter() {}

    public static <T> boolean allows(Collection<T> samples, boolean whitelist, Predicate<T> matches) {
        return samples.stream().anyMatch(matches) == whitelist;
    }
}
