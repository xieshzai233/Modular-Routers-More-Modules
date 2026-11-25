package io.github.xieshzai233.routerlogistics.logic;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;
import org.junit.jupiter.api.Test;

class ChemicalRadiationPolicyTest {
    @Test void radioactiveSamplesRequireOptInButOrdinarySamplesDoNot() {
        assertFalse(ChemicalRadiationPolicy.allowsRadioactivity(true, false));
        assertTrue(ChemicalRadiationPolicy.allowsRadioactivity(true, true));
        assertTrue(ChemicalRadiationPolicy.allowsRadioactivity(false, false));
        assertTrue(ChemicalRadiationPolicy.allowsRadioactivity(false, true));
    }

    @Test void whitelistAndEmptyBlacklistCannotBypassMissingAugment() {
        assertFalse(allows("waste", List.of("waste"), true, true, false));
        assertFalse(allows("waste", List.of(), false, true, false));
        assertFalse(allows("waste", List.of("oxygen"), false, true, false));
    }

    @Test void augmentedModuleStillAppliesExactSampleFiltersAndEmptyListRules() {
        assertTrue(allows("waste", List.of("waste"), true, true, true));
        assertFalse(allows("waste", List.of("oxygen"), true, true, true));
        assertFalse(allows("waste", List.of("waste"), false, true, true));
        assertTrue(allows("waste", List.of("oxygen"), false, true, true));
        assertFalse(allows("waste", List.of(), true, true, true));
        assertTrue(allows("waste", List.of(), false, true, true));
    }

    @Test void savedRadioactiveSamplesDoNotBlockOrdinaryChemicalsAfterRemoval() {
        assertTrue(allows("oxygen", List.of("waste", "oxygen"), true, false, false));
        assertTrue(allows("oxygen", List.of("waste"), false, false, false));
        assertFalse(allows("oxygen", List.of("waste", "oxygen"), false, false, false));
        assertFalse(allows("waste", List.of("waste", "oxygen"), true, true, false));
    }

    private static boolean allows(String chemical, List<String> samples, boolean whitelist,
                                  boolean radioactive, boolean augmented) {
        return ChemicalRadiationPolicy.allowsTransfer(samples, whitelist, radioactive, augmented, chemical::equals);
    }
}
