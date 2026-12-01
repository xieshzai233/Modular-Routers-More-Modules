package io.github.xieshzai233.routerlogistics.integration;

/** Maps the 9x4 inventory widget (three main rows, then the hotbar) to player inventory slot indices. */
public final class InventorySlotOrder {
    public static final int CELLS = 36;

    private InventorySlotOrder() {}

    /** Widget cell 0 is inventory slot 9; widget cells 27-35 are the hotbar (slots 0-8). */
    public static int toInventoryIndex(int cell) {
        return Math.floorMod(cell + 9, CELLS);
    }
}
