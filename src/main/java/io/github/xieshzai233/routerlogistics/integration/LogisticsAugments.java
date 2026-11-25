package io.github.xieshzai233.routerlogistics.integration;

import io.github.xieshzai233.routerlogistics.RouterLogistics;
import me.desht.modularrouters.core.ModDataComponents;
import me.desht.modularrouters.item.augment.AugmentItem;
import me.desht.modularrouters.item.module.ModuleItem;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.ItemContainerContents;

/** Module augments used by Router Logistics.  Compatibility is deliberately narrow. */
public final class LogisticsAugments {
    private LogisticsAugments() {}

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

    public static final class RadiationSafety extends AugmentItem {
        @Override public Component getExtraInfo(int count, ItemStack stack) {
            return Component.translatable("item.mr_more_modules.radiation_safety_augment.info");
        }

        @Override public int getMaxAugments(ModuleItem module) {
            return module instanceof ChemicalModuleOptions ? 1 : 0;
        }

        // Read the holder being edited, not a client claim or a compiled snapshot.
        public static boolean isInstalled(ItemStack module) {
            return module.getItem() instanceof ChemicalModuleOptions
                    && module.getOrDefault(ModDataComponents.AUGMENTS, ItemContainerContents.EMPTY).stream()
                    .limit(SLOTS).anyMatch(stack -> stack.is(RouterLogistics.RADIATION_SAFETY_AUGMENT.get()));
        }
    }

    private static boolean supports(ModuleItem module) {
        return module instanceof FluidModule3
                || module instanceof ChemicalModuleOptions
                || module instanceof LogisticsModule;
    }
}
