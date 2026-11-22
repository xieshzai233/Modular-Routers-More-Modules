package io.github.xieshzai233.routerlogistics.logic;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;

import io.github.xieshzai233.routerlogistics.mode.ModeRegistry;
import org.junit.jupiter.api.Test;

class InternalModeRegistryTest {
    @Test void onlyRegisteredMarkerSelectsAMode() {
        var registry = new ModeRegistry<Object, String>();
        var marker = new Object();
        var unrelated = new Object();
        assertTrue(registry.isEmpty());
        registry.register(marker, "mode");
        assertTrue(registry.select(List.of(unrelated)).isEmpty());
        assertEquals("mode", registry.select(List.of(unrelated, marker, marker)).orElseThrow());
    }

    @Test void conflictingModesNeverDependOnSlotOrder() {
        var registry = new ModeRegistry<Object, String>();
        var first = new Object();
        var second = new Object();
        registry.register(first, "first");
        registry.register(second, "second");
        assertTrue(registry.select(List.of(first, second)).isEmpty());
        assertTrue(registry.select(List.of(second, first)).isEmpty());
        assertThrows(IllegalArgumentException.class, () -> registry.register(first, "duplicate"));
    }
}
