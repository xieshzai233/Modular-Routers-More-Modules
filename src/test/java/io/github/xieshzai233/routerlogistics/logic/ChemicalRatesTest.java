package io.github.xieshzai233.routerlogistics.logic;

import static org.junit.jupiter.api.Assertions.*;

import org.junit.jupiter.api.Test;

class ChemicalRatesTest {
    @Test void firstUpgradeNeverCutsSingleOrMultipleModulesBaseThroughput() {
        assertEquals(500, ChemicalRates.allowance(500, ChemicalRates.bonus(0)));
        assertEquals(600, ChemicalRates.allowance(500, ChemicalRates.bonus(1)));
        assertEquals(500, totalForTwoModules(0));
        assertEquals(600, totalForTwoModules(1));
        assertEquals(1_000, totalForTwoModules(5));
    }

    @Test void onlyConfirmedDeliveryAboveTheBaselineSpendsBonus() {
        assertEquals(0, ChemicalRates.bonusUsed(250, 200));
        assertEquals(50, ChemicalRates.bonusUsed(250, 300));
        assertEquals(4_000, ChemicalRates.allowance(4_000, ChemicalRates.bonus(35)));
    }

    private int totalForTwoModules(int upgrades) {
        int bonus = ChemicalRates.bonus(upgrades);
        int first = ChemicalRates.allowance(250, bonus);
        return first + ChemicalRates.allowance(250, bonus - ChemicalRates.bonusUsed(250, first));
    }
}
