package io.github.xieshzai233.routerlogistics.logic;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

class SettingSpecTest {
    @Test void everyProfileExposesItsDocumentedKeys() {
        assertEquals(5, SettingSpec.global(SettingSpec.Profile.TIMER).size());
        assertEquals(4, SettingSpec.global(SettingSpec.Profile.FLUID_DISTRIBUTION).size());
        assertEquals(1, SettingSpec.global(SettingSpec.Profile.FLUID_MK3).size());
        assertEquals(2, SettingSpec.global(SettingSpec.Profile.CHEMICAL_SINGLE).size());
        assertEquals(3, SettingSpec.global(SettingSpec.Profile.CHEMICAL_DISTRIBUTION).size());
        assertEquals(1, SettingSpec.target(SettingSpec.Profile.FLUID_DISTRIBUTION).size());
        assertTrue(SettingSpec.target(SettingSpec.Profile.CHEMICAL_SINGLE).isEmpty());
    }

    @Test void rangesAndTypesAreEnforced() {
        assertTrue(SettingSpec.valid(SettingSpec.Profile.FLUID_DISTRIBUTION, "strategy", 2, false));
        assertFalse(SettingSpec.valid(SettingSpec.Profile.FLUID_DISTRIBUTION, "strategy", 3, false));
        assertFalse(SettingSpec.valid(SettingSpec.Profile.FLUID_DISTRIBUTION, "below", 2, false));
        assertTrue(SettingSpec.valid(SettingSpec.Profile.FLUID_DISTRIBUTION, "weight", 1, true));
        assertFalse(SettingSpec.valid(SettingSpec.Profile.FLUID_DISTRIBUTION, "weight", 0, true));
        assertTrue(SettingSpec.valid(SettingSpec.Profile.CHEMICAL_SINGLE, "pull", 1, false));
        assertFalse(SettingSpec.valid(SettingSpec.Profile.FLUID_MK3, "pull", 1, false));
        assertTrue(SettingSpec.valid(SettingSpec.Profile.FLUID_MK3, "cooldown", 40, false));
    }

    @Test void fluidMk3DirectionChoiceMatchesTheComponentDirectionOnReopen() {
        assertEquals(0, SettingSpec.fluidDirectionChoice(false));
        assertEquals(1, SettingSpec.fluidDirectionChoice(true));
    }

    @Test void dualThresholdsMustNotCross() {
        assertTrue(SettingSpec.validPair(1, 2));
        assertFalse(SettingSpec.validPair(2, 2));
        assertFalse(SettingSpec.validPair(3, 2));
    }
}
