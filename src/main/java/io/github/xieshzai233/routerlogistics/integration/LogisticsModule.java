package io.github.xieshzai233.routerlogistics.integration;

import java.util.Comparator;
import java.util.List;

import io.github.xieshzai233.routerlogistics.RouterLogistics;
import io.github.xieshzai233.routerlogistics.logic.Quarantine;
import io.github.xieshzai233.routerlogistics.logic.TransferProbe;
import me.desht.modularrouters.api.matching.IItemMatcher;
import me.desht.modularrouters.block.tile.ModularRouterBlockEntity;
import me.desht.modularrouters.client.util.TintColor;
import me.desht.modularrouters.config.ConfigHolder;
import me.desht.modularrouters.container.ModuleMenu;
import me.desht.modularrouters.core.ModItems;
import me.desht.modularrouters.item.module.SenderModule2;
import me.desht.modularrouters.logic.ModuleTarget;
import me.desht.modularrouters.logic.compiled.CompiledModule;
import me.desht.modularrouters.logic.filter.matchers.FluidMatcher;
import me.desht.modularrouters.logic.settings.TransferDirection;
import net.minecraft.ChatFormatting;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.inventory.MenuType;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.item.context.UseOnContext;
import net.neoforged.neoforge.capabilities.Capabilities;
import net.neoforged.neoforge.fluids.FluidStack;

/** Same-dimension fluid distributor, using stock direction and target selection. */
public final class LogisticsModule extends SenderModule2 {
    public LogisticsModule() { super(ModItems.moduleProps(), Logic::new); }
    @Override public IItemMatcher getFilterItemMatcher(ItemStack stack) { return new FluidMatcher(stack); }
    @Override public TintColor getItemTint() { return TintColor.WHITE; }
    @Override public int getMaxTargets() { return 8; }
    @Override public MenuType<? extends ModuleMenu> getMenuType() { return RouterLogistics.DISTRIBUTION_MENU.get(); }
    @Override public int getEnergyCost(ItemStack stack) { return ConfigHolder.common.energyCosts.fluidModule2EnergyCost.get(); }

    @Override public boolean isValidTarget(UseOnContext context) {
        var level = context.getLevel();
        var pos = context.getClickedPos();
        return level.isLoaded(pos) && TransferProbe.read(TransferProbe.Op.FLUID_BINDING, () ->
                level.getCapability(Capabilities.FluidHandler.BLOCK, pos, context.getClickedFace()) != null, false);
    }

    @Override public void appendHoverText(ItemStack stack, Item.TooltipContext context, List<Component> lines, TooltipFlag flag) {
        super.appendHoverText(stack, context, lines, flag);
        if (!FluidRemainder.canRun(stack.getCount())) {
            lines.add(Component.translatable("item.mr_more_modules.fluid_distribution_module.single_only").withStyle(ChatFormatting.YELLOW));
        }
        FluidRemainder.addNotes(stack, lines);
    }

    static List<ModuleTarget> orderedTargets(List<ModuleTarget> targets) {
        return targets.stream().sorted(Comparator.comparingLong((ModuleTarget t) -> t.gPos.pos().asLong())
                .thenComparingInt(t -> t.face == null ? -1 : t.face.ordinal())).toList();
    }

    static String targetKey(ModuleTarget target) {
        return target.gPos.dimension().location() + "/" + target.gPos.pos().asLong() + "/"
                + (target.face == null ? "none" : target.face.getName());
    }

    private static final class Logic extends CompiledModule {
        private final ItemStack stack;
        private boolean executing;

        private Logic(ModularRouterBlockEntity router, ItemStack stack) { super(router, stack); this.stack = stack; }

        @Override public boolean shouldExecute() {
            return super.shouldExecute() || FluidRemainder.canReturn(stack.getCount(), stack.getMaxStackSize(), SettingsStore.state(stack));
        }

        @Override public void onCompiled(ModularRouterBlockEntity router) {
            super.onCompiled(router);
            SettingsStore.resetTimingIfRemoved(router, stack, getAugmentCount(RouterLogistics.TIMING_AUGMENT::get) > 0);
        }

        @Override public boolean execute(ModularRouterBlockEntity router) {
            if (executing || !FluidRemainder.canRun(stack.getCount()) || !(router.getLevel() instanceof ServerLevel level)) return false;
            var before = SettingsStore.state(stack);
            var state = before.copy();
            long now = level.getGameTime();
            if (SettingsStore.quarantine(state, null).blocked(now)) return false;
            executing = true;
            try {
                if (state.contains(FluidRemainder.RETURN_ONLY)) {
                    FluidRemainder.tryReturn(router, level, stack, state);
                    return false;
                }
                boolean timing = getAugmentCount(RouterLogistics.TIMING_AUGMENT::get) > 0;
                if (timing && !SettingsStore.timingReady(state, now, TimingSettings.read(stack))) return false;
                boolean moved = route(router, level, state);
                if (moved && timing) SettingsStore.timingSuccess(state, now);
                return moved;
            } finally {
                if (!before.equals(state)) { SettingsStore.saveState(stack, state); router.setChanged(); }
                executing = false;
            }
        }

        private boolean route(ModularRouterBlockEntity router, ServerLevel level, CompoundTag state) {
            var settings = StockRouting.settings(stack);
            var direction = settings.direction();
            int limit = router.getCurrentFluidTransferAllowance(direction);
            if (limit <= 0) return false;
            var item = TransferProbe.read(TransferProbe.Op.DISTRIBUTOR_BUFFER, router::getFluidHandler, null);
            if (item == null) return false;
            var buffer = FluidTransfer.buffer(router, item);
            var targets = orderedTargets(getTargets());
            long now = level.getGameTime();
            for (var target : StockRouting.candidates(router, targets, settings.strategy(), state.getInt("cursor"))) {
                String key = targetKey(target);
                if (!target.isSameWorld(level) || router.getBlockPos().equals(target.gPos.pos())
                        || !level.isLoaded(target.gPos.pos()) || SettingsStore.quarantine(state, key).blocked(now)) continue;
                var remote = TransferProbe.read(TransferProbe.Op.DISTRIBUTOR_TARGET, () -> target.getFluidHandler().orElse(null), null);
                if (remote == null) continue;
                boolean pull = direction == TransferDirection.TO_ROUTER;
                int moved = FluidTransfer.move(router, state, key, key, direction, pull ? remote : buffer,
                        pull ? buffer : remote, limit, this::allows, stack);
                if (moved > 0 || SettingsStore.quarantine(state, key).blocked(now)) {
                    state.putInt("cursor", StockRouting.after(targets, target));
                    if (!SettingsStore.quarantine(state, key).blocked(now)) SettingsStore.storeQuarantine(state, key, Quarantine.CLEAR);
                    return moved > 0;
                }
            }
            return false;
        }

        private boolean allows(FluidStack fluid) { return getFilter().testFluid(fluid.getFluid()); }
    }
}
