package io.github.xieshzai233.routerlogistics.integration;

import java.util.List;

import me.desht.modularrouters.client.util.TintColor;
import me.desht.modularrouters.item.upgrade.UpgradeItem;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.ItemStack;

/** Router-level upgrades.  The actual budgets are consumed by the add-on modules. */
public final class LogisticsUpgrades {
    private LogisticsUpgrades() {}

    public static final class ChemicalTransfer extends UpgradeItem {
        @Override protected void addExtraInformation(ItemStack stack, List<Component> tooltip) {
            tooltip.add(Component.translatable("item.mr_more_modules.chemical_transfer_upgrade.info"));
        }

        @Override public TintColor getItemTint() { return TintColor.WHITE; }
        @Override public int getInstalledStackLimit() { return 35; }
        @Override public boolean isCompatibleWith(UpgradeItem other) { return true; }
    }
}
