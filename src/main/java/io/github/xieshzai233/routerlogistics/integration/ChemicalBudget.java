package io.github.xieshzai233.routerlogistics.integration;

import io.github.xieshzai233.routerlogistics.logic.ChemicalRates;
import me.desht.modularrouters.block.tile.ModularRouterBlockEntity;

/** Only the additive upgrade bonus is shared across the router's modules. */
final class ChemicalBudget {
    private static final String KEY = "routerlogistics_chemical_bonus";
    private static final String TICK = "tick";
    private static final String USED = "used";
    private ChemicalBudget() {}

    /** Tracks one module's use of its base before charging the shared bonus. */
    static final class Pass {
        private final ModularRouterBlockEntity router;
        private final int upgrades;
        private int baseRemaining;

        Pass(ModularRouterBlockEntity router, int base, int upgrades) {
            this.router = router;
            this.baseRemaining = base;
            this.upgrades = upgrades;
        }

        int allowance() { return ChemicalBudget.allowance(router, baseRemaining, upgrades); }

        void charge(int possibleDelivery) {
            commit(router, baseRemaining, possibleDelivery, upgrades);
            baseRemaining = Math.max(0, baseRemaining - possibleDelivery);
        }
    }

    private static int allowance(ModularRouterBlockEntity router, int base, int upgrades) {
        if (upgrades <= 0) return ChemicalRates.allowance(base, 0);
        var tag = router.getExtensionData().getCompound(KEY);
        int used = tag.contains(TICK) && tag.getLong(TICK) == router.nonNullLevel().getGameTime() ? tag.getInt(USED) : 0;
        return ChemicalRates.allowance(base, Math.max(0, ChemicalRates.bonus(upgrades) - used));
    }

    private static void commit(ModularRouterBlockEntity router, int base, int possibleDelivery, int upgrades) {
        int bonusUsed = ChemicalRates.bonusUsed(base, possibleDelivery);
        if (upgrades <= 0 || bonusUsed == 0) return;
        long now = router.nonNullLevel().getGameTime();
        var tag = router.getExtensionData().getCompound(KEY);
        int used = tag.contains(TICK) && tag.getLong(TICK) == now ? tag.getInt(USED) : 0;
        tag.putLong(TICK, now);
        tag.putInt(USED, Math.min(ChemicalRates.bonus(upgrades), used + bonusUsed));
        router.getExtensionData().put(KEY, tag);
        router.setChanged();
    }
}
