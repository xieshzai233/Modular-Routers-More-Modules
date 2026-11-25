package io.github.xieshzai233.routerlogistics.integration;

import java.util.List;
import java.util.function.Predicate;

import io.github.xieshzai233.routerlogistics.RouterLogistics;
import io.github.xieshzai233.routerlogistics.logic.ChemicalRadiationPolicy;
import io.github.xieshzai233.routerlogistics.logic.ChemicalRates;
import io.github.xieshzai233.routerlogistics.logic.Quarantine;
import io.github.xieshzai233.routerlogistics.logic.TransferProbe;
import me.desht.modularrouters.ModularRouters;
import me.desht.modularrouters.block.tile.ModularRouterBlockEntity;
import me.desht.modularrouters.client.render.area.IPositionProvider;
import me.desht.modularrouters.client.util.TintColor;
import me.desht.modularrouters.core.ModItems;
import me.desht.modularrouters.item.module.IRangedModule;
import me.desht.modularrouters.item.module.ITargetedModule;
import me.desht.modularrouters.item.module.ModuleItem;
import me.desht.modularrouters.logic.ModuleTarget;
import me.desht.modularrouters.logic.compiled.CompiledModule;
import me.desht.modularrouters.logic.settings.TransferDirection;
import mekanism.api.chemical.ChemicalStack;
import mekanism.api.chemical.IChemicalHandler;
import net.minecraft.core.GlobalPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.level.Level;

/** Chemical modules: direct handler-to-handler transfer through one compatible tank in the buffer. */
public class ChemicalModule extends ModuleItem implements ChemicalModuleOptions {
    public enum Variant { ADJACENT, REMOTE, CROSS_DIMENSION, DISTRIBUTION }
    private static final int UNIT_RATE = 250;
    private final Variant variant;

    private ChemicalModule(Variant variant) {
        super(ModItems.moduleProps(), (router, stack) -> new Logic(router, stack, variant));
        this.variant = variant;
    }

    public static final class Adjacent extends ChemicalModule {
        public Adjacent() { super(Variant.ADJACENT); }
        @Override public boolean isDirectional() { return true; }
    }

    public static ChemicalModule adjacent() { return new Adjacent(); }
    public Variant variant() { return variant; }
    @Override public boolean isDistribution() { return variant == Variant.DISTRIBUTION; }
    @Override public TintColor getItemTint() { return TintColor.WHITE; }

    @Override public net.minecraft.world.inventory.MenuType<? extends me.desht.modularrouters.container.ModuleMenu> getMenuType() {
        return isDistribution() ? RouterLogistics.DISTRIBUTION_MENU.get() : RouterLogistics.LOGISTICS_MENU.get();
    }

    @Override public int getEnergyCost(ItemStack stack) {
        var costs = me.desht.modularrouters.config.ConfigHolder.common.energyCosts;
        return switch (variant) {
            case ADJACENT -> costs.senderModule1EnergyCost.get();
            case REMOTE -> costs.senderModule2EnergyCost.get();
            case CROSS_DIMENSION -> costs.senderModule3EnergyCost.get();
            case DISTRIBUTION -> costs.distributorModuleEnergyCost.get();
        };
    }

    @Override public boolean isItemValidForFilter(ItemStack stack) {
        if (stack.isEmpty()) return true;
        // Native MR clicks do not provide the owning module here. Radioactive edits use our checked ghost packet.
        return ChemicalFilterSamples.idFromContainer(stack, false) != null;
    }

    public static ChemicalStack chemicalFrom(ItemStack stack) {
        var handler = ChemicalTankSlot.onCopy(stack.copyWithCount(1));
        if (handler == null) return null;
        return TransferProbe.read(TransferProbe.Op.CHEMICAL_FILTER_SAMPLE, () -> {
            for (int slot = 0; slot < handler.getChemicalTanks(); slot++) {
                var sample = handler.getChemicalInTank(slot);
                if (!sample.isEmpty()) return sample.copy();
            }
            return null;
        }, null);
    }

    public static class Bound extends ChemicalModule implements ITargetedModule, IPositionProvider {
        public Bound(Variant variant) {
            super(variant);
            if (variant == Variant.ADJACENT) throw new IllegalArgumentException("Adjacent module has no stored targets");
        }
        @Override public boolean isRangeLimited() { return variant() != Variant.CROSS_DIMENSION; }
        @Override public int getMaxTargets() { return variant() == Variant.DISTRIBUTION ? 8 : 1; }
        @Override public boolean canOperateInDimension(ResourceKey<Level> dimension) {
            return !ModularRouters.getDimensionBlacklist().test(dimension.location());
        }
        @Override public boolean isValidTarget(UseOnContext context) {
            return ChemicalTankSlot.BLOCK != null && context.getLevel().isLoaded(context.getClickedPos())
                    && TransferProbe.read(TransferProbe.Op.CHEMICAL_MODULE_BINDING,
                    () -> context.getLevel().getCapability(ChemicalTankSlot.BLOCK, context.getClickedPos(),
                            context.getClickedFace()) != null, false);
        }
    }

    public static final class Ranged extends Bound implements IRangedModule {
        public Ranged(Variant variant) {
            super(variant);
            if (variant == Variant.CROSS_DIMENSION) throw new IllegalArgumentException("Unlimited variant is not ranged");
        }
        @Override public int getBaseRange() { return 24; }
        @Override public int getHardMaxRange() { return 64; }
    }

    private static final class Logic extends CompiledModule {
        private final ItemStack moduleStack;
        private final Variant variant;
        private boolean executing;
        /** Filter samples are fixed while compiled; a filter edit recompiles the module. Null until read successfully. */
        private List<ChemicalStack> samples;

        Logic(ModularRouterBlockEntity router, ItemStack stack, Variant variant) {
            super(router, stack);
            this.moduleStack = stack;
            this.variant = variant;
        }

        @Override protected boolean shouldStoreRawFilterItems() { return true; }

        @Override public void onCompiled(ModularRouterBlockEntity router) {
            super.onCompiled(router);
            SettingsStore.resetTimingIfRemoved(router, moduleStack, getAugmentCount(RouterLogistics.TIMING_AUGMENT::get) > 0);
        }

        @Override public boolean execute(ModularRouterBlockEntity router) {
            if (!(router.getLevel() instanceof ServerLevel level) || executing) return false;
            long now = level.getGameTime();
            var state = SettingsStore.state(moduleStack);
            var before = state.copy();
            if (SettingsStore.quarantine(state, null).blocked(now)) return false;
            var tank = ChemicalTankSlot.installed(router);
            if (tank == null) return false;
            var settings = StockRouting.settings(moduleStack);
            boolean useTiming = getAugmentCount(RouterLogistics.TIMING_AUGMENT::get) > 0;
            var samples = filterSamples();
            if (samples == null) {
                // An unreadable sample is not a filter result: back off and say why instead of idling silently.
                SettingsStore.markFault(state, null, now, Quarantine.Reason.TARGET_UNREADABLE);
                RouterLogistics.LOGGER.warn("Chemical module at {} cannot read its filter samples; retrying after backoff",
                        router.getBlockPos());
                SettingsStore.saveState(moduleStack, state);
                router.setChanged();
                return false;
            }
            if (SettingsStore.quarantine(state, null).active()) SettingsStore.storeQuarantine(state, null, Quarantine.CLEAR);
            boolean whitelist = getFilter().isWhiteList();
            boolean radiationSafety = getAugmentCount(RouterLogistics.RADIATION_SAFETY_AUGMENT::get) > 0;
            Predicate<ChemicalStack> filter = stack -> ChemicalRadiationPolicy.allowsTransfer(
                    samples, whitelist, stack.isRadioactive(), radiationSafety,
                    sample -> ChemicalStack.isSameChemical(sample, stack));
            int batchMultiplier = 1 << Math.min(3, getAugmentCount(RouterLogistics.CHEMICAL_TRANSFER_AUGMENT::get));
            int base = (int) Math.min(ChemicalRates.MODULE_CAP, (long) UNIT_RATE * getItemsPerTick(router) * batchMultiplier);
            int upgrades = router.getUpgradeCount(RouterLogistics.CHEMICAL_TRANSFER_UPGRADE.get());
            var pass = new ChemicalBudget.Pass(router, base, upgrades);
            int limit = pass.allowance();
            if (limit <= 0) return false;
            boolean pull = settings.direction() == TransferDirection.TO_ROUTER;
            executing = true;
            try {
                if (useTiming && !SettingsStore.timingReady(state, now, TimingSettings.read(moduleStack))) return false;
                int moved;
                if (variant == Variant.DISTRIBUTION) {
                    moved = route(router, state, pass, tank, filter, limit, settings);
                } else {
                    var bound = variant == Variant.ADJACENT ? adjacentTarget(router, level) : getTarget();
                    if (bound == null) return false;
                    String key = LogisticsModule.targetKey(bound);
                    if (SettingsStore.quarantine(state, key).blocked(now)) return false;
                    var remote = ChemicalTargets.resolve(router, bound, variant == Variant.CROSS_DIMENSION);
                    if (remote == null) return false;
                    moved = gatherOrSend(router, state, pass, tank, remote, key, limit, filter, pull);
                }
                if (moved == 0) return false;
                if (useTiming) SettingsStore.timingSuccess(state, now);
                return true;
            } finally {
                if (!before.equals(state)) {
                    SettingsStore.saveState(moduleStack, state);
                    router.setChanged();
                }
                executing = false;
            }
        }

        private List<ChemicalStack> filterSamples() {
            if (samples != null) return samples;
            var raw = getFilter().getRawStacks();
            var read = raw.stream().map(ChemicalModule::chemicalFrom).filter(java.util.Objects::nonNull).toList();
            if (read.size() != raw.size()) return null;
            samples = read;
            return samples;
        }

        private int transfer(ModularRouterBlockEntity router, CompoundTag state, ChemicalBudget.Pass pass, IChemicalHandler source, IChemicalHandler dest,
                             String key, TransferDirection direction, ChemicalTransfer.Candidate candidate, int limit) {
            int simulatedCapacity = ChemicalTransfer.capacity(dest,
                    candidate.sample().copyWithAmount(Math.min(limit, candidate.sample().getAmount())));
            if (simulatedCapacity <= 0) return 0;
            var origin = TransferJournal.origin(router);
            var result = ChemicalTransfer.move(source, dest, candidate, limit, simulatedCapacity);
            pass.charge((int) result.quotaCharge());
            if (result.pending() != null) {
                var pending = result.pending();
                var lookup = router.nonNullLevel().registryAccess();
                var entry = TransferJournal.fault(router, state, origin, key, key, direction, "chemical", pending.stage(),
                        () -> pending.sample().saveOptional(lookup), pending.amount(), result.fault());
                TransferJournal.account(entry, result, stack -> stack.saveOptional(lookup));
                router.setChanged();
            } else if (result.extracted() > 0) {
                router.setChanged();
                if (result.delivered() > 0) SettingsStore.storeQuarantine(state, key, Quarantine.CLEAR);
            }
            return (int) result.delivered();
        }

        private int gatherOrSend(ModularRouterBlockEntity router, CompoundTag state, ChemicalBudget.Pass pass, IChemicalHandler tank, IChemicalHandler remote,
                                 String key, int limit, Predicate<ChemicalStack> filter, boolean pull) {
            var source = pull ? remote : tank;
            var dest = pull ? tank : remote;
            var direction = pull ? TransferDirection.TO_ROUTER : TransferDirection.FROM_ROUTER;
            for (var candidate : ChemicalTransfer.candidates(source, limit, filter,
                    pull || !variant.equals(Variant.DISTRIBUTION) ? 0 : state.getInt("chemical_slot_cursor"))) {
                int moved = transfer(router, state, pass, source, dest, key, direction, candidate, limit);
                if (moved > 0 || SettingsStore.quarantine(state, key).blocked(router.nonNullLevel().getGameTime())) {
                    if (!pull && variant == Variant.DISTRIBUTION) state.putInt("chemical_slot_cursor", candidate.slot() + 1);
                    return moved;
                }
            }
            return 0;
        }

        private int route(ModularRouterBlockEntity router, CompoundTag state, ChemicalBudget.Pass pass, IChemicalHandler tank,
                          Predicate<ChemicalStack> filter, int limit,
                          me.desht.modularrouters.logic.compiled.CompiledDistributorModule.DistributorSettings settings) {
            var targets = LogisticsModule.orderedTargets(getTargets());
            long now = router.nonNullLevel().getGameTime();
            boolean pull = settings.direction() == TransferDirection.TO_ROUTER;
            for (var target : StockRouting.candidates(router, targets, settings.strategy(), state.getInt("cursor"))) {
                String key = LogisticsModule.targetKey(target);
                if (SettingsStore.quarantine(state, key).blocked(now)) continue;
                var remote = ChemicalTargets.resolve(router, target, false);
                if (remote == null) continue;
                int moved = gatherOrSend(router, state, pass, tank, remote, key, limit, filter, pull);
                if (moved > 0 || SettingsStore.quarantine(state, key).blocked(now)) {
                    state.putInt("cursor", StockRouting.after(targets, target));
                    return moved;
                }
            }
            return 0;
        }

        private ModuleTarget adjacentTarget(ModularRouterBlockEntity router, ServerLevel level) {
            var facing = getAbsoluteFacing();
            var pos = router.getBlockPos().relative(facing);
            String translationKey = level.isLoaded(pos) ? level.getBlockState(pos).getBlock().getDescriptionId() : "";
            return new ModuleTarget(GlobalPos.of(level.dimension(), pos), facing.getOpposite(), translationKey);
        }
    }
}
