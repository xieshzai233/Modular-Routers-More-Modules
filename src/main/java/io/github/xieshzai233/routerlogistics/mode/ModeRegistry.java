package io.github.xieshzai233.routerlogistics.mode;

import java.util.IdentityHashMap;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;

/** Internal mode selection. With competing distinct markers, no mode is selected. */
public final class ModeRegistry<K, M> {
    private final Map<K, M> entries = new IdentityHashMap<>();

    public void register(K marker, M mode) {
        Objects.requireNonNull(marker);
        Objects.requireNonNull(mode);
        if (entries.putIfAbsent(marker, mode) != null) throw new IllegalArgumentException("Mode marker already registered");
    }

    public boolean isEmpty() { return entries.isEmpty(); }

    public Optional<M> select(Iterable<K> installedMarkers) {
        K selected = null;
        for (K marker : installedMarkers) {
            if (!entries.containsKey(marker)) continue;
            if (selected != null && selected != marker) return Optional.empty();
            selected = marker;
        }
        return Optional.ofNullable(entries.get(selected));
    }
}
