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
import net.neoforged.neoforge.fluids.FluidUtil;
import net.neoforged.neoforge.fluids.capability.IFluidHandler;

/** Cross-dimensional variant of the stock fluid module, supporting tanks and bucket-style world interactions. */
public final class FluidModule3 extends ModuleItem implements ITargetedModule, IPositionProvider {
    public FluidModule3() { super(ModItems.moduleProps(), Compiled::new); }
    @Override public boolean isRangeLimited() { return false; }
    @Override public TintColor getItemTint() { return TintColor.WHITE; }
    @Override public boolean isFluidModule() { return true; }
    @Override public int getEnergyCost(ItemStack stack) { return ConfigHolder.common.energyCosts.fluidModule2EnergyCost.get(); }
    @Override public MenuType<? extends ModuleMenu> getMenuType() { return RouterLogistics.FLUID_MENU.get(); }
    @Override public IItemMatcher getFilterItemMatcher(ItemStack stack) { return new FluidMatcher(stack); }
    @Override public boolean isItemValidForFilter(ItemStack stack) {
        return stack.isEmpty() || stack.getItem() instanceof SmartFilterItem || stack.getCount() == 1
                && FluidUtil.getFluidContained(stack).filter(fluid -> !fluid.isEmpty()).isPresent();
    }

    @Override public boolean canOperateInDimension(ResourceKey<Level> dimension) {
        return !ModularRouters.getDimensionBlacklist().test(dimension.location());
    }

    @Override public boolean isValidTarget(UseOnContext context) {
        // A solid face can anchor an adjacent bucket placement, even without a fluid capability.
        return context.getLevel().isLoaded(context.getClickedPos());
    }

    @Override public net.minecraft.world.InteractionResult useOn(UseOnContext context) {
        var player = context.getPlayer();
        if (player != null && player.isShiftKeyDown()) {
            var hit = sourceHit(context.getLevel(), player);
            if (hit != null) return super.useOn(new UseOnContext(player, context.getHand(), hit));
        }
        return super.useOn(context);
    }

    @Override public net.minecraft.world.InteractionResultHolder<ItemStack> onSneakRightClick(ItemStack stack, Level level,
            net.minecraft.world.entity.player.Player player, net.minecraft.world.InteractionHand hand) {
        var hit = sourceHit(level, player);
        if (hit != null) return new net.minecraft.world.InteractionResultHolder<>(
                super.useOn(new UseOnContext(player, hand, hit)), stack);
        return super.onSneakRightClick(stack, level, player, hand);
    }

    private static net.minecraft.world.phys.BlockHitResult sourceHit(Level level, net.minecraft.world.entity.player.Player player) {
        var hit = getPlayerPOVHitResult(level, player, net.minecraft.world.level.ClipContext.Fluid.SOURCE_ONLY);
        return hit.getType() == net.minecraft.world.phys.HitResult.Type.BLOCK && level.isLoaded(hit.getBlockPos())
                && level.getFluidState(hit.getBlockPos()).isSource()
                && level.getBlockState(hit.getBlockPos()).getBlock() instanceof net.minecraft.world.level.block.BucketPickup ? hit : null;
    }

    @Override public void appendHoverText(ItemStack stack, net.minecraft.world.item.Item.TooltipContext context,
                                           java.util.List<net.minecraft.network.chat.Component> lines,
                                           net.minecraft.world.item.TooltipFlag flag) {
        super.appendHoverText(stack, context, lines, flag);
        FluidRemainder.addNotes(stack, lines);
    }

    private static final class Compiled extends CompiledFluidModule {
        private final ItemStack moduleStack;
        private boolean executing;
        Compiled(ModularRouterBlockEntity router, ItemStack stack) {
            super(router, stack);
            moduleStack = stack;
        }
        @Override public boolean shouldExecute() {
            return super.shouldExecute() || FluidRemainder.canReturn(moduleStack.getCount(), moduleStack.getMaxStackSize(),
                    SettingsStore.state(moduleStack));
        }

        @Override public void onCompiled(ModularRouterBlockEntity router) {
            super.onCompiled(router);
            SettingsStore.resetTimingIfRemoved(router, moduleStack, getAugmentCount(RouterLogistics.TIMING_AUGMENT::get) > 0);
        }

        @Override public boolean execute(ModularRouterBlockEntity router) {
            if (executing || !FluidRemainder.canRun(moduleStack.getCount()) || !(router.getLevel() instanceof ServerLevel origin)) return false;
            long now = origin.getGameTime();
            var state = SettingsStore.state(moduleStack);
            if (SettingsStore.quarantine(state, null).blocked(now)) return false;
            var before = state.copy();
            executing = true;
            try {
                if (state.contains(FluidRemainder.RETURN_ONLY)) {
                    FluidRemainder.tryReturn(router, origin, moduleStack, state);
                    return false;
                }
                boolean useTiming = getAugmentCount(RouterLogistics.TIMING_AUGMENT::get) > 0;
                if (useTiming && !SettingsStore.timingReady(state, now, TimingSettings.read(moduleStack))) return false;
                var target = getTarget();
                if (target == null) return false;
                var blacklist = ModularRouters.getDimensionBlacklist();
                if (blacklist.test(origin.dimension().location()) || blacklist.test(target.gPos.dimension().location())) return false;
                var remote = origin.getServer().getLevel(target.gPos.dimension());
                if (remote == null || !remote.isLoaded(target.gPos.pos())
                        || remote == origin && target.gPos.pos().equals(router.getBlockPos())) return false;
                var item = TransferProbe.read(TransferProbe.Op.FLUID_MK3_BUFFER, router::getFluidHandler, null);
                if (item == null) return false;
                var direction = getFluidDirection();
                int limit = Math.min(getMaxTransfer(), router.getCurrentFluidTransferAllowance(direction));
                if (limit <= 0) return false;
                var buffer = FluidTransfer.buffer(router, item);
                // An errored capability lookup is not proof that the target is a world-fluid port.
                var capability = TransferProbe.read(TransferProbe.Op.FLUID_MK3_TARGET, target::getFluidHandler, null);
                if (capability == null) return false;
                int moved;
                if (capability.isPresent()) {
                    var handler = capability.get();
                    if (!TransferProbe.read(TransferProbe.Op.FLUID_MK3_REGULATION, () -> regulationAllows(handler, direction), false)) return false;
                    boolean pull = direction == TransferDirection.TO_ROUTER;
                    moved = FluidTransfer.move(router, state, LogisticsModule.targetKey(target), null, direction,
                            pull ? handler : buffer, pull ? buffer : handler, limit, this::allows, moduleStack);
                } else {
                    moved = WorldFluidTransfer.move(router, remote, target, state, moduleStack, buffer, direction,
                            isForceEmpty(), limit, this::allows);
                }
                if (moved == 0) return false;
                if (!SettingsStore.quarantine(state, null).blocked(now)) SettingsStore.storeQuarantine(state, null, Quarantine.CLEAR);
                if (useTiming) SettingsStore.timingSuccess(state, now);
                return true;
            } finally {
                if (!before.equals(state)) { SettingsStore.saveState(moduleStack, state); router.setChanged(); }
                executing = false;
            }
        }

        private boolean allows(net.neoforged.neoforge.fluids.FluidStack stack) {
            return getFilter().testFluid(stack.getFluid());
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
