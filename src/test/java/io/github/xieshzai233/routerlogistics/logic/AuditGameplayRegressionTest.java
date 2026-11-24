package io.github.xieshzai233.routerlogistics.logic;

import static org.junit.jupiter.api.Assertions.*;

import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.Test;

class AuditGameplayRegressionTest {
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
