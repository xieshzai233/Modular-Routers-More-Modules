package io.github.xieshzai233.routerlogistics.integration;

import me.desht.modularrouters.item.augment.AugmentItem;
import me.desht.modularrouters.item.module.ModuleItem;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.ItemStack;

/** Module augments used by Router Logistics.  Compatibility is deliberately narrow. */
public final class LogisticsAugments {
    private LogisticsAugments() {}

    public static final class AdvancedRegulator extends AugmentItem {
        @Override public Component getExtraInfo(int count, ItemStack stack) {
            return Component.translatable("item.mr_more_modules.advanced_regulator_augment.info");
        }

        @Override public int getMaxAugments(ModuleItem module) {
            return module instanceof me.desht.modularrouters.item.module.SenderModule1
                    || module instanceof me.desht.modularrouters.item.module.SenderModule2
                    || module instanceof me.desht.modularrouters.item.module.SenderModule3 ? 1 : 0;
        }
    }

    public static final class Timing extends AugmentItem {
        @Override public Component getExtraInfo(int count, ItemStack stack) {
            return Component.translatable("item.mr_more_modules.timing_augment.info");
        }

        @Override public int getMaxAugments(ModuleItem module) {
            return supports(module) ? 1 : 0;
        }
    }

    public static final class ChemicalTransfer extends AugmentItem {
        @Override public Component getExtraInfo(int count, ItemStack stack) {
            return Component.translatable("item.mr_more_modules.chemical_transfer_augment.info");
        }

        @Override public int getMaxAugments(ModuleItem module) {
            return module instanceof ChemicalModuleOptions ? 3 : 0;
        }
    }

    private static boolean supports(ModuleItem module) {
        return module instanceof FluidModule3
                || module instanceof ChemicalModuleOptions
                || module instanceof LogisticsModule;
    }
}
