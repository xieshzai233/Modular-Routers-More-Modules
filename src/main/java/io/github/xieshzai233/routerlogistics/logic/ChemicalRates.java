package io.github.xieshzai233.routerlogistics.logic;

/** A module's baseline is never spent from the router-wide upgrade bonus. */
public final class ChemicalRates {
    public static final int MODULE_CAP = 4_000;
    private ChemicalRates() {}

    public static int bonus(int upgrades) { return 100 * Math.clamp(upgrades, 0, 35); }
    public static int allowance(int base, int bonusLeft) { return Math.min(MODULE_CAP, base + bonusLeft); }
    public static int bonusUsed(int base, int delivered) { return Math.max(0, delivered - base); }
}
