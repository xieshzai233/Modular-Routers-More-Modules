package io.github.xieshzai233.routerlogistics.integration;

import me.desht.modularrouters.client.util.TintColor;
import me.desht.modularrouters.item.upgrade.UpgradeItem;

/** Router-level upgrades.  The actual budgets are consumed by the add-on modules. */
public final class LogisticsUpgrades {
    private LogisticsUpgrades() {}

    public static final class ChemicalTransfer extends UpgradeItem {
        @Override public TintColor getItemTint() { return TintColor.WHITE; }
        @Override public int getInstalledStackLimit() { return 4; }
        @Override public boolean isCompatibleWith(UpgradeItem other) { return true; }
    }
}
