package io.github.xieshzai233.routerlogistics.integration;

import me.desht.modularrouters.block.tile.ModularRouterBlockEntity;
import net.minecraft.nbt.CompoundTag;

/** Server-authoritative per-router chemical allowance shared by all chemical modules. */
final class ChemicalBudget {
    private static final String KEY = "routerlogistics_chemical_budget";
    private static final String TICK = "tick";
    private static final String REMAINING = "remaining";
    private static final int CAP = 4_000;
    private ChemicalBudget() {}

    /** How much of the request the router may spend this tick. Nothing is consumed yet. */
    static int allowance(ModularRouterBlockEntity router, int requested, int upgradeCount) {
        int wanted = Math.max(0, requested);
        if (upgradeCount <= 0) return wanted;
        CompoundTag tag = router.getExtensionData().getCompound(KEY);
        if (!spentThisTick(tag, router.nonNullLevel().getGameTime())) {
            return Math.min(wanted, Math.min(CAP, 250 + 100 * upgradeCount));
        }
        return Math.min(wanted, Math.max(0, tag.getInt(REMAINING)));
    }

    /** Charge only what actually moved, so a refused transfer does not starve other modules. */
    static void commit(ModularRouterBlockEntity router, int used, int upgradeCount) {
        if (upgradeCount <= 0 || used <= 0) return;
        long now = router.nonNullLevel().getGameTime();
        CompoundTag tag = router.getExtensionData().getCompound(KEY);
        if (!spentThisTick(tag, now)) {
            tag.putLong(TICK, now);
            tag.putInt(REMAINING, Math.min(CAP, 250 + 100 * upgradeCount));
        }
        tag.putInt(REMAINING, Math.max(0, tag.getInt(REMAINING) - used));
        router.getExtensionData().put(KEY, tag);
        router.setChanged();
    }

    private static boolean spentThisTick(CompoundTag tag, long now) {
        return tag.contains(TICK) && tag.getLong(TICK) == now;
    }
}
