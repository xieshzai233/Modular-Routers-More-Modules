package io.github.xieshzai233.routerlogistics.logic;

import static org.junit.jupiter.api.Assertions.*;

import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.Test;

class AuditGameplayRegressionTest {
    @Test void pendingEditsAreSentBeforeNavigationEvenWithinTheDebounceWindow() {
        var queue = new PendingEdit();
        var messages = new ArrayList<String>();
        queue.edited();
        queue.tick(() -> messages.add("settings"));
        queue.flush(() -> messages.add("settings"));
        messages.add("open router");
        queue.flush(() -> messages.add("duplicate settings"));
        for (int tick = 0; tick < 5; tick++) queue.tick(() -> messages.add("duplicate settings"));
        assertEquals(List.of("settings", "open router"), messages);
    }

    @Test void typingStillCoalescesUpdatesAndSendsAfterFourTicks() {
        var queue = new PendingEdit();
        var messages = new ArrayList<String>();
        queue.edited();
        queue.tick(() -> messages.add("settings"));
        queue.edited();
        for (int tick = 0; tick < 3; tick++) queue.tick(() -> messages.add("settings"));
        assertTrue(messages.isEmpty());
        queue.tick(() -> messages.add("settings"));
        assertEquals(List.of("settings"), messages);
    }

    @Test void pullingShowsNoInactiveStrategyOrWeightControls() {
        for (var profile : List.of(SettingSpec.Profile.FLUID_DISTRIBUTION, SettingSpec.Profile.CHEMICAL_DISTRIBUTION)) {
            assertFalse(SettingSpec.visibleTargets(profile, false).isEmpty());
            assertTrue(SettingSpec.visibleTargets(profile, true).isEmpty());
            assertTrue(SettingSpec.visibleGlobal(profile, true).stream().noneMatch(f -> f.key().equals("strategy")));
            assertTrue(SettingSpec.visibleGlobal(profile, false).stream().anyMatch(f -> f.key().equals("strategy")));
            assertTrue(SettingSpec.visibleGlobal(profile, true).stream().anyMatch(f -> f.key().equals("pull")));
        }
    }

    @Test void emptyWhitelistNeverOpensWhileSamplesAreBeingEdited() {
        var samples = new ArrayList<String>();
        assertFalse(SampleFilter.allows(samples, true, "A"::equals));
        assertTrue(SampleFilter.allows(samples, false, "A"::equals));
        samples.add("A");
        assertTrue(SampleFilter.allows(samples, true, "A"::equals));
        assertFalse(SampleFilter.allows(samples, true, "B"::equals));
        assertFalse(SampleFilter.allows(samples, false, "A"::equals));
        samples.clear();
        assertFalse(SampleFilter.allows(samples, true, "A"::equals));
    }

    @Test void continuousSourceSlotsRotateInsteadOfAlwaysPickingSlotZero() {
        int[] moved = {0, 0};
        int start = 0;
        for (int pass = 0; pass < 8; pass++) {
            int selected = Allocation.cyclicIndex(start, 0, moved.length);
            moved[selected]++;
            start = selected + 1;
        }
        assertArrayEquals(new int[]{4, 4}, moved);
        assertEquals(0, Allocation.cyclicIndex(3, 1, 2));
        assertEquals(1, Allocation.cyclicIndex(Integer.MAX_VALUE, 0, 2));
    }
}
