package io.github.xieshzai233.routerlogistics.integration;

import me.desht.modularrouters.item.augment.AugmentItem;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.ItemStack;
import me.desht.modularrouters.item.module.ModuleItem;

/** Module augments used by Router Logistics.  Compatibility is deliberately narrow. */
public final class LogisticsAugments {
    private LogisticsAugments() {}

    public static final class RemoteCondition extends AugmentItem {
        @Override public Component getExtraInfo(int count, ItemStack stack) {
            return Component.translatable("item.routerlogistics.remote_inventory_augment.info");
        }

        @Override public int getMaxAugments(ModuleItem module) {
            return supports(module) ? 1 : 0;
        }
    }

    public static final class DualThreshold extends AugmentItem {
        @Override public Component getExtraInfo(int count, ItemStack stack) {
            return Component.translatable("item.routerlogistics.dual_threshold_augment.info");
        }

        @Override public int getMaxAugments(ModuleItem module) {
            return supports(module) ? 1 : 0;
        }
    }

    public static final class Timing extends AugmentItem {
        @Override public Component getExtraInfo(int count, ItemStack stack) {
            return Component.translatable("item.routerlogistics.timing_augment.info");
        }

        @Override public int getMaxAugments(ModuleItem module) {
            return supports(module) ? 1 : 0;
        }
    }

    public static final class ChemicalTransfer extends AugmentItem {
        @Override public Component getExtraInfo(int count, ItemStack stack) {
            return Component.translatable("item.routerlogistics.chemical_transfer_augment.info");
        }

        @Override public int getMaxAugments(ModuleItem module) {
            return module.getClass().getName().contains("ChemicalModule") ? 4 : 0;
        }
    }

    private static boolean supports(ModuleItem module) {
        return module instanceof FluidModule3
                || module.getClass().getName().contains("ChemicalModule")
                || module instanceof LogisticsModule logistics && logistics.kind() == LogisticsModule.Kind.FLUID;
    }
}
