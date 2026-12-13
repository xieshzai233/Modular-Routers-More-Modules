package io.github.xieshzai233.routerlogistics.integration;

/** Maps the 9x4 inventory widget (three main rows, then the hotbar) to player inventory slot indices. */
public final class InventorySlotOrder {
    public static final int CELLS = 36;

    public static final int SLOT = 18, HOTBAR_GAP = 4;

    public static int inventoryCellAt(int x, int y) {
        if (x < 0 || x >= 9 * SLOT || y < 0 || y >= 4 * SLOT + HOTBAR_GAP) return -1;
        if (y >= 3 * SLOT && y < 3 * SLOT + HOTBAR_GAP) return -1;
        return x / SLOT + 9 * ((y >= 3 * SLOT ? y - HOTBAR_GAP : y) / SLOT);
    }

    private InventorySlotOrder() {}

    /** Widget cell 0 is inventory slot 9; widget cells 27-35 are the hotbar (slots 0-8). */
    public static int toInventoryIndex(int cell) {
        return Math.floorMod(cell + 9, CELLS);
    }
}
