package io.github.xieshzai233.routerlogistics.integration;

import me.desht.modularrouters.item.augment.AugmentItem;
import me.desht.modularrouters.item.module.ModuleItem;

/** Module augments used by Router Logistics.  Compatibility is deliberately narrow. */
public final class LogisticsAugments {
    private LogisticsAugments() {}

    public static final class RemoteCondition extends AugmentItem {
        @Override public int getMaxAugments(ModuleItem module) {
            return supports(module) ? 1 : 0;
        }
    }

    public static final class DualThreshold extends AugmentItem {
        @Override public int getMaxAugments(ModuleItem module) {
            return supports(module) ? 1 : 0;
        }
    }

    public static final class Timing extends AugmentItem {
        @Override public int getMaxAugments(ModuleItem module) {
            return supports(module) ? 1 : 0;
        }
    }

    public static final class ChemicalTransfer extends AugmentItem {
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
