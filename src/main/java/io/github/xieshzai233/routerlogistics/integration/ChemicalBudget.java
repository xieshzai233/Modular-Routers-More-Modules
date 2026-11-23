package io.github.xieshzai233.routerlogistics.integration;

import me.desht.modularrouters.block.tile.ModularRouterBlockEntity;
import net.minecraft.nbt.CompoundTag;

/** Server-authoritative per-router chemical allowance shared by all chemical modules. */
final class ChemicalBudget {
    private static final String KEY = "routerlogistics_chemical_budget";
    private static final String TICK = "tick";
    private static final String REMAINING = "remaining";
    private ChemicalBudget() {}

    static int request(ModularRouterBlockEntity router, int requested, int upgradeCount) {
        if (upgradeCount <= 0) return Math.max(0, requested);
        CompoundTag tag = router.getExtensionData().getCompound(KEY);
        long now = router.nonNullLevel().getGameTime();
        if (!tag.contains(TICK) || tag.getLong(TICK) != now) {
            tag.putLong(TICK, now);
            tag.putInt(REMAINING, Math.min(4_000, 1_000 * upgradeCount));
        }
        int allowed = Math.min(Math.max(0, requested), Math.max(0, tag.getInt(REMAINING)));
        tag.putInt(REMAINING, tag.getInt(REMAINING) - allowed);
        router.getExtensionData().put(KEY, tag);
        router.setChanged();
        return allowed;
    }
}
