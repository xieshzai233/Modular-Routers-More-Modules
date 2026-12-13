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

    @Test void routerInventoryUsesASeparateHotbar() {
        for (int cell = 0; cell < 36; cell++) {
            int x = cell % 9 * 18, y = cell / 9 * 18 + (cell >= 27 ? 4 : 0);
            assertEquals(cell, InventorySlotOrder.inventoryCellAt(x, y));
            assertEquals(cell, InventorySlotOrder.inventoryCellAt(x + 17, y + 17));
        }
        for (int y = 54; y < 58; y++) assertEquals(-1, InventorySlotOrder.inventoryCellAt(0, y));
        assertEquals(-1, InventorySlotOrder.inventoryCellAt(-1, 0));
        assertEquals(-1, InventorySlotOrder.inventoryCellAt(162, 0));
        assertEquals(-1, InventorySlotOrder.inventoryCellAt(0, -1));
        assertEquals(-1, InventorySlotOrder.inventoryCellAt(0, 76));
    }

    @Test void mappingStaysInsideTheInventory() {
        for (int cell = 0; cell < InventorySlotOrder.CELLS; cell++) {
            int slot = InventorySlotOrder.toInventoryIndex(cell);
            assertTrue(slot >= 0 && slot < InventorySlotOrder.CELLS, "cell " + cell);
        }
    }
}
