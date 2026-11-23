package io.github.xieshzai233.routerlogistics.integration;

import io.github.xieshzai233.routerlogistics.RouterLogistics;
import io.github.xieshzai233.routerlogistics.logic.Quarantine;
import io.github.xieshzai233.routerlogistics.logic.TransferProbe;
import me.desht.modularrouters.ModularRouters;
import me.desht.modularrouters.block.tile.ModularRouterBlockEntity;
import me.desht.modularrouters.client.render.area.IPositionProvider;
import me.desht.modularrouters.client.util.TintColor;
import me.desht.modularrouters.config.ConfigHolder;
import me.desht.modularrouters.container.ModuleMenu;
import me.desht.modularrouters.core.ModItems;
import me.desht.modularrouters.item.module.ITargetedModule;
import me.desht.modularrouters.item.module.ModuleItem;
import me.desht.modularrouters.item.smartfilter.SmartFilterItem;
import me.desht.modularrouters.logic.compiled.CompiledFluidModule;
import me.desht.modularrouters.logic.settings.TransferDirection;
import me.desht.modularrouters.logic.filter.matchers.FluidMatcher;
import me.desht.modularrouters.api.matching.IItemMatcher;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.inventory.MenuType;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.level.Level;
import net.neoforged.neoforge.capabilities.Capabilities;
import net.neoforged.neoforge.fluids.FluidUtil;
import net.neoforged.neoforge.fluids.capability.IFluidHandler;

/** Cross-dimensional variant of the stock fluid module, limited to capability-backed containers. */
public final class FluidModule3 extends ModuleItem implements ITargetedModule, IPositionProvider {
    public FluidModule3() { super(ModItems.moduleProps(), Compiled::new); }
    @Override public boolean isRangeLimited() { return false; }
    @Override public TintColor getItemTint() { return TintColor.WHITE; }
    @Override public boolean isFluidModule() { return true; }
    @Override public int getEnergyCost(ItemStack stack) { return ConfigHolder.common.energyCosts.fluidModule2EnergyCost.get(); }
    @Override public MenuType<? extends ModuleMenu> getMenuType() { return RouterLogistics.LOGISTICS_MENU.get(); }
    @Override public IItemMatcher getFilterItemMatcher(ItemStack stack) { return new FluidMatcher(stack); }
    @Override public boolean isItemValidForFilter(ItemStack stack) {
        return stack.isEmpty() || stack.getItem() instanceof SmartFilterItem || stack.getCount() == 1
                && FluidUtil.getFluidContained(stack).filter(fluid -> !fluid.isEmpty()).isPresent();
    }

    @Override public boolean canOperateInDimension(ResourceKey<Level> dimension) {
        return !ModularRouters.getDimensionBlacklist().test(dimension.location());
    }

    @Override public boolean isValidTarget(UseOnContext context) {
        return context.getLevel().isLoaded(context.getClickedPos()) && TransferProbe.read("Fluid Mk3 target binding",
                () -> context.getLevel().getCapability(Capabilities.FluidHandler.BLOCK,
                        context.getClickedPos(), context.getClickedFace()) != null, false);
    }

    private static final class Compiled extends CompiledFluidModule {
        private final ItemStack moduleStack;
        private boolean executing;
        Compiled(ModularRouterBlockEntity router, ItemStack stack) {
            super(router, stack);
            moduleStack = stack;
        }
        @Override public boolean execute(ModularRouterBlockEntity router) {
            var target = getTarget();
            if (executing || !(router.getLevel() instanceof ServerLevel origin) || target == null) return false;
            long now = origin.getGameTime();
            var state = SettingsStore.state(moduleStack);
            boolean useTiming = getAugmentCount(RouterLogistics.TIMING_AUGMENT::get) > 0;
            long legacyCooldown = moduleStack.getOrDefault(net.minecraft.core.component.DataComponents.CUSTOM_DATA,
                    net.minecraft.world.item.component.CustomData.EMPTY).copyTag().getLong("routerlogistics_timing_cooldown");
            if (useTiming && now < Math.max(legacyCooldown, state.getLong("timing_cooldown_until"))) return false;
            if (!TransferJournal.hasRoom(state) || SettingsStore.quarantine(state, null).blocked(now)) return false;
            var blacklist = ModularRouters.getDimensionBlacklist();
            if (blacklist.test(origin.dimension().location()) || blacklist.test(target.gPos.dimension().location())) return false;
            var remote = origin.getServer().getLevel(target.gPos.dimension());
            if (remote == null || !remote.isLoaded(target.gPos.pos())
                    || remote == origin && target.gPos.pos().equals(router.getBlockPos())) return false;
            var capability = TransferProbe.read("Fluid Mk3 bound capability", () -> target.getFluidHandler().orElse(null), null);
            var item = TransferProbe.read("Fluid Mk3 buffer capability", router::getFluidHandler, null);
            if (capability == null || item == null) return false;
            var direction = getFluidDirection();
            int limit = Math.min(getMaxTransfer(), router.getCurrentFluidTransferAllowance(direction));
            if (limit <= 0 || !TransferProbe.read("Fluid Mk3 regulation", () -> regulationAllows(capability, direction), false)) return false;
            var buffer = FluidTransfer.buffer(router, item);
            var before = state.copy();
            var key = LogisticsModule.targetKey(target);
            executing = true;
            try {
                boolean pull = direction == TransferDirection.TO_ROUTER;
                int moved = FluidTransfer.move(router, state, key, null, direction,
                        pull ? capability : buffer, pull ? buffer : capability, limit,
                        stack -> getFilter().testFluid(stack.getFluid()));
                if (moved == 0) return false;
                router.transferredFluid(moved, direction);
                if (!SettingsStore.quarantine(state, null).blocked(now)) {
                    SettingsStore.storeQuarantine(state, null, Quarantine.CLEAR);
                }
                if (useTiming) state.putLong("timing_cooldown_until",
                        now + SettingsStore.read(SettingsStore.config(moduleStack), "cooldown", 20));
                return true;
            } finally {
                if (!before.equals(state)) {
                    SettingsStore.saveState(moduleStack, state);
                    router.setChanged();
                }
                executing = false;
            }
        }

        // Preserve the stock start/stop threshold for the bound tank in either direction.
        private boolean regulationAllows(IFluidHandler remote, TransferDirection direction) {
            int threshold = getRegulationAmount();
            if (threshold <= 0) return true;
            long amount = 0, capacity = 0;
            for (int tank = 0; tank < remote.getTanks(); tank++) {
                amount += remote.getFluidInTank(tank).getAmount();
                if (!isRegulateAbsolute()) capacity += remote.getTankCapacity(tank);
            }
            long level = isRegulateAbsolute() ? amount : capacity <= 0 ? 0 : (long) (100.0 * amount / capacity);
            return direction == TransferDirection.TO_ROUTER ? level > threshold : level < threshold;
        }
    }
}
