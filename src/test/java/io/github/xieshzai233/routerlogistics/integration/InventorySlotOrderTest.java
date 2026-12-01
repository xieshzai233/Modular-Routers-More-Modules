package io.github.xieshzai233.routerlogistics.integration;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

/** The 9x4 widget lists the three main rows first and the hotbar last. */
class InventorySlotOrderTest {
    @Test void firstMainRowCellMapsToInventorySlotNine() {
        assertEquals(9, InventorySlotOrder.toInventoryIndex(0));
        assertEquals(17, InventorySlotOrder.toInventoryIndex(8));
    }

    @Test void lastMainRowCellMapsToInventorySlotThirtyFive() {
        assertEquals(35, InventorySlotOrder.toInventoryIndex(26));
    }

    @Test void hotbarRowWrapsToSlotsZeroThroughEight() {
        assertEquals(0, InventorySlotOrder.toInventoryIndex(27));
        assertEquals(8, InventorySlotOrder.toInventoryIndex(35));
    }

    @Test void mappingStaysInsideTheInventory() {
        for (int cell = 0; cell < InventorySlotOrder.CELLS; cell++) {
            int slot = InventorySlotOrder.toInventoryIndex(cell);
            assertTrue(slot >= 0 && slot < InventorySlotOrder.CELLS, "cell " + cell);
        }
    }
}
