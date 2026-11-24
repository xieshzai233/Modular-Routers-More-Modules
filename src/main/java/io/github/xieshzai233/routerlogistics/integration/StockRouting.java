package io.github.xieshzai233.routerlogistics.integration;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

import me.desht.modularrouters.block.tile.ModularRouterBlockEntity;
import me.desht.modularrouters.core.ModDataComponents;
import me.desht.modularrouters.logic.ModuleTarget;
import me.desht.modularrouters.logic.compiled.CompiledDistributorModule.DistributorSettings;
import me.desht.modularrouters.logic.compiled.CompiledDistributorModule.DistributionStrategy;
import me.desht.modularrouters.logic.settings.TransferDirection;
import net.minecraft.world.item.ItemStack;

public final class StockRouting {
    private StockRouting() {}

    public static DistributorSettings settings(ItemStack stack) {
        var component = stack.get(ModDataComponents.DISTRIBUTOR_SETTINGS.get());
        return component != null ? component : legacy(SettingsStore.config(stack).getBoolean("pull"));
    }

    static DistributorSettings legacy(boolean pull) {
        return new DistributorSettings(DistributionStrategy.ROUND_ROBIN,
                pull ? TransferDirection.TO_ROUTER : TransferDirection.FROM_ROUTER);
    }

    /** Same selection rules as the stock distributor, with stable tie order and no chunk loads. */
    static List<ModuleTarget> candidates(ModularRouterBlockEntity router, List<ModuleTarget> targets,
                                         DistributionStrategy strategy, int cursor) {
        var order = new ArrayList<>(targets);
        if (order.isEmpty()) return order;
        return switch (strategy) {
            case RANDOM -> List.of(order.get(router.nonNullLevel().random.nextInt(order.size())));
            case ROUND_ROBIN -> {
                java.util.Collections.rotate(order, -Math.floorMod(cursor, order.size()));
                yield order;
            }
            case NEAREST_FIRST, FURTHEST_FIRST -> {
                Comparator<ModuleTarget> distance = Comparator.comparingDouble(t -> t.gPos.pos().distSqr(router.getBlockPos()));
                order.sort(strategy == DistributionStrategy.NEAREST_FIRST ? distance : distance.reversed());
                yield order;
            }
        };
    }

    static int after(List<ModuleTarget> targets, ModuleTarget target) {
        return (targets.indexOf(target) + 1) % targets.size();
    }
}
