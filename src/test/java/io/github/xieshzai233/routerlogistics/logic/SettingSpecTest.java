package io.github.xieshzai233.routerlogistics.logic;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

class SettingSpecTest {
    @Test void everyProfileExposesItsDocumentedKeys() {
        assertEquals(5, SettingSpec.global(SettingSpec.Profile.CONDITION).size());
        assertEquals(7, SettingSpec.global(SettingSpec.Profile.TIMER).size());
        assertTrue(SettingSpec.global(SettingSpec.Profile.ENERGY).isEmpty());
        assertEquals(6, SettingSpec.global(SettingSpec.Profile.FLUID_DISTRIBUTION).size());
        assertEquals(5, SettingSpec.global(SettingSpec.Profile.CHEMICAL_SINGLE).size());
        assertEquals(1, SettingSpec.target(SettingSpec.Profile.FLUID_DISTRIBUTION).size());
        assertEquals(4, SettingSpec.target(SettingSpec.Profile.ENERGY).size());
    }

    @Test void rangesAndTypesAreEnforced() {
        assertTrue(SettingSpec.valid(SettingSpec.Profile.FLUID_DISTRIBUTION, "strategy", 2, false));
        assertFalse(SettingSpec.valid(SettingSpec.Profile.FLUID_DISTRIBUTION, "strategy", 3, false));
        assertFalse(SettingSpec.valid(SettingSpec.Profile.FLUID_DISTRIBUTION, "below", 2, false));
        assertTrue(SettingSpec.valid(SettingSpec.Profile.FLUID_DISTRIBUTION, "weight", 1, true));
        assertFalse(SettingSpec.valid(SettingSpec.Profile.FLUID_DISTRIBUTION, "weight", 0, true));
        assertTrue(SettingSpec.valid(SettingSpec.Profile.ENERGY, "priority", -5, true));
        assertFalse(SettingSpec.valid(SettingSpec.Profile.ENERGY, "weight", 1, true));
        assertFalse(SettingSpec.valid(SettingSpec.Profile.FLUID_MK3, "pull", 1, false));
    }

    @Test void dualThresholdsMustNotCross() {
        assertTrue(SettingSpec.validPair(1, 2));
        assertFalse(SettingSpec.validPair(2, 2));
        assertFalse(SettingSpec.validPair(3, 2));
    }
}
