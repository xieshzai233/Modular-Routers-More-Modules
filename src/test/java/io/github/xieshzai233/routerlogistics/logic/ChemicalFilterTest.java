package io.github.xieshzai233.routerlogistics.logic;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import net.minecraft.resources.ResourceLocation;
import org.junit.jupiter.api.Test;

class ChemicalFilterTest {
    private static ResourceLocation chemical(String name) {
        return ResourceLocation.fromNamespaceAndPath("mekanism", name);
    }

    @Test void emptyBlacklistAllowsValidChemicalsButEmptyWhitelistDoesNot() {
        var filter = new ChemicalFilter();
        assertTrue(filter.accepts(chemical("oxygen")));
        assertFalse(filter.accepts(null));
        assertTrue(filter.configure(false, null, false));
        assertFalse(filter.accepts(chemical("oxygen")));
    }

    @Test void storedFilterKeepsIdentityAndWhitelistMode() {
        var filter = new ChemicalFilter();
        filter.configure(false, chemical("oxygen"), true);
        var restored = ChemicalFilter.load(filter.save());
        assertTrue(restored.accepts(chemical("oxygen")));
        assertFalse(restored.accepts(chemical("hydrogen")));
        restored.configure(false, chemical("oxygen"), false);
        assertFalse(restored.accepts(chemical("oxygen")));
    }

    @Test void capsDistinctEntriesWithoutRejectingAnExistingOne() {
        var filter = new ChemicalFilter();
        for (int i = 0; i < ChemicalFilter.MAX_ENTRIES; i++) {
            assertTrue(filter.configure(true, chemical("entry_" + i), true));
        }
        assertTrue(filter.configure(true, chemical("entry_1"), true));
        assertFalse(filter.configure(true, chemical("overflow"), true));
        assertFalse(filter.accepts(chemical("entry_1")));
        assertTrue(filter.accepts(chemical("overflow")));
    }
}
