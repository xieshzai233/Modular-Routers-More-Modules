package io.github.xieshzai233.routerlogistics.integration;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Predicate;

import io.github.xieshzai233.routerlogistics.RouterLogistics;
import io.github.xieshzai233.routerlogistics.logic.Allocation;
import io.github.xieshzai233.routerlogistics.logic.ChemicalRates;
import io.github.xieshzai233.routerlogistics.logic.Quarantine;
import io.github.xieshzai233.routerlogistics.logic.SampleFilter;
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
import net.minecraft.core.component.DataComponents;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.CustomData;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.level.Level;

/** Chemical modules: direct handler-to-handler transfer through one compatible tank in the buffer. */
public class ChemicalModule extends ModuleItem implements ChemicalModuleOptions {
    public enum Variant { ADJACENT, REMOTE, CROSS_DIMENSION, DISTRIBUTION }
    private static final String STATE = "routerlogistics_chemical_state";
    private static final int UNIT_RATE = 250;
    private static final int TIMING_COOLDOWN_TICKS = 20;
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
        return RouterLogistics.LOGISTICS_MENU.get();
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
        return stack.isEmpty() || chemicalFrom(stack) != null;
    }

    private static ChemicalStack chemicalFrom(ItemStack stack) {
        var handler = ChemicalTankSlot.onCopy(stack.copy());
        if (handler == null) return null;
        return TransferProbe.read("chemical filter sample", () -> {
            for (int slot = 0; slot < handler.getChemicalTanks(); slot++) {
                var sample = handler.getChemicalInTank(slot);
                if (!sample.isEmpty()) return sample.copy();
            }
            return null;
        }, null);
    }

    public static final class Bound extends ChemicalModule implements ITargetedModule, IRangedModule, IPositionProvider {
        public Bound(Variant variant) {
            super(variant);
            if (variant == Variant.ADJACENT) throw new IllegalArgumentException("Adjacent module has no stored targets");
        }
        @Override public boolean isRangeLimited() { return variant() != Variant.CROSS_DIMENSION; }
        @Override public int getMaxTargets() { return variant() == Variant.DISTRIBUTION ? 8 : 1; }
        @Override public int getBaseRange() { return 24; }
        @Override public int getHardMaxRange() { return 64; }
        @Override public boolean canOperateInDimension(ResourceKey<Level> dimension) {
            return !ModularRouters.getDimensionBlacklist().test(dimension.location());
        }
        @Override public boolean isValidTarget(UseOnContext context) {
            return ChemicalTankSlot.BLOCK != null && context.getLevel().isLoaded(context.getClickedPos())
                    && TransferProbe.read("chemical module binding",
                    () -> context.getLevel().getCapability(ChemicalTankSlot.BLOCK, context.getClickedPos(),
                            context.getClickedFace()) != null, false);
        }
    }

    private static final class Logic extends CompiledModule {
        private final ItemStack moduleStack;
        private final Variant variant;
        private boolean executing;

        Logic(ModularRouterBlockEntity router, ItemStack stack, Variant variant) {
            super(router, stack);
            this.moduleStack = stack;
            this.variant = variant;
        }

        @Override protected boolean shouldStoreRawFilterItems() { return true; }

        @Override public boolean execute(ModularRouterBlockEntity router) {
            if (!(router.getLevel() instanceof ServerLevel level) || executing) return false;
            long now = level.getGameTime();
            var state = SettingsStore.state(moduleStack);
            var before = state.copy();
            if (!TransferJournal.hasRoom(state) || SettingsStore.quarantine(state, null).blocked(now)) return false;
            var tank = ChemicalTankSlot.installed(router);
            if (tank == null) return false;
            var config = SettingsStore.config(moduleStack);
            boolean useTiming = getAugmentCount(RouterLogistics.TIMING_AUGMENT::get) > 0;
            var legacy = moduleStack.getOrDefault(DataComponents.CUSTOM_DATA, CustomData.EMPTY).copyTag().getCompound(STATE);
            if (useTiming && now < Math.max(state.getLong("timing_cooldown_until"), legacy.getLong("timing_cooldown_until"))) return false;
            var samples = getFilter().getRawStacks().stream().map(ChemicalModule::chemicalFrom)
                    .filter(java.util.Objects::nonNull).toList();
            if (samples.size() != getFilter().getRawStacks().size()) return false;
            boolean whitelist = getFilter().isWhiteList();
            Predicate<ChemicalStack> filter = stack -> !stack.isRadioactive()
                    && SampleFilter.allows(samples, whitelist, sample -> ChemicalStack.isSameChemical(sample, stack));
            int batchMultiplier = 1 << Math.min(3, getAugmentCount(RouterLogistics.CHEMICAL_TRANSFER_AUGMENT::get));
            int base = (int) Math.min(ChemicalRates.MODULE_CAP, (long) UNIT_RATE * getItemsPerTick(router) * batchMultiplier);
            int upgrades = router.getUpgradeCount(RouterLogistics.CHEMICAL_TRANSFER_UPGRADE.get());
            var pass = new ChemicalBudget.Pass(router, base, upgrades);
            int limit = pass.allowance();
            if (limit <= 0) return false;
            boolean pull = config.getBoolean("pull");
            executing = true;
            try {
                int moved;
                if (variant == Variant.DISTRIBUTION) {
                    moved = pull ? gather(router, state, pass, tank, filter, limit) : distribute(router, state, pass, tank, filter, config, limit);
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
                if (useTiming) state.putLong("timing_cooldown_until", now + SettingsStore.read(config, "cooldown", TIMING_COOLDOWN_TICKS));
                return true;
            } finally {
                if (!before.equals(state)) {
                    SettingsStore.saveState(moduleStack, state);
                    router.setChanged();
                }
                executing = false;
            }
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
            for (var candidate : ChemicalTransfer.candidates(source, limit, filter)) {
                int moved = transfer(router, state, pass, source, dest, key, direction, candidate, limit);
                if (moved > 0 || SettingsStore.quarantine(state, key).blocked(router.nonNullLevel().getGameTime())) return moved;
            }
            return 0;
        }

        private static final String FAIRNESS = "allocation_fairness";

        private long[] fairnessCarry(CompoundTag state, List<ModuleTarget> targets) {
            var stored = state.getCompound(FAIRNESS);
            long[] carry = new long[targets.size()];
            for (int i = 0; i < targets.size(); i++) carry[i] = stored.getLong(LogisticsModule.targetKey(targets.get(i)));
            return carry;
        }

        private void storeFairness(CompoundTag state, List<ModuleTarget> targets, long[] carry) {
            var stored = new CompoundTag();
            for (int i = 0; i < targets.size(); i++) {
                if (carry[i] != 0) stored.putLong(LogisticsModule.targetKey(targets.get(i)), carry[i]);
            }
            if (stored.isEmpty()) state.remove(FAIRNESS);
            else state.put(FAIRNESS, stored);
        }

        private int distribute(ModularRouterBlockEntity router, CompoundTag state, ChemicalBudget.Pass pass, IChemicalHandler tank,
                               Predicate<ChemicalStack> filter, CompoundTag config, int limit) {
            var targets = LogisticsModule.orderedTargets(getTargets());
            if (targets.isEmpty()) return 0;
            long now = router.nonNullLevel().getGameTime();
            var remotes = new ArrayList<IChemicalHandler>();
            var weights = new ArrayList<Integer>();
            for (var target : targets) {
                String key = LogisticsModule.targetKey(target);
                remotes.add(SettingsStore.quarantine(state, key).blocked(now) ? null : ChemicalTargets.resolve(router, target, false));
                weights.add(Math.max(1, SettingsStore.targetTag(config, key).getInt("weight")));
            }
            var strategy = switch (config.getInt("strategy")) {
                case 1 -> Allocation.FluidStrategy.WEIGHTED;
                case 2 -> Allocation.FluidStrategy.AVAILABLE_CAPACITY;
                default -> Allocation.FluidStrategy.ROUND_ROBIN;
            };
            String fairnessSignature = strategy.name();
            for (int i = 0; i < targets.size(); i++) {
                fairnessSignature += "|" + LogisticsModule.targetKey(targets.get(i)) + "=" + weights.get(i);
            }
            if (!fairnessSignature.equals(state.getString("fairness_signature"))) {
                state.remove(FAIRNESS);
                state.putString("fairness_signature", fairnessSignature);
            }
            String cursorKey = strategy == Allocation.FluidStrategy.ROUND_ROBIN ? "cursor" : "fair_cursor";
            int start = Math.floorMod(state.getInt(cursorKey), targets.size());
            long[] initialCarry = fairnessCarry(state, targets);
            for (var candidate : ChemicalTransfer.candidates(tank, limit, filter, state.getInt("chemical_slot_cursor"))) {
                long[] carry = initialCarry.clone();
                var capacities = new ArrayList<Allocation.FluidTarget>();
                for (int i = 0; i < remotes.size(); i++) {
                    capacities.add(new Allocation.FluidTarget(weights.get(i), ChemicalTransfer.capacity(remotes.get(i), candidate.sample())));
                }
                int[] plan = Allocation.fluidFair(capacities, (int) candidate.sample().getAmount(), start, strategy, carry);
                int moved = 0;
                int next = start;
                for (int offset = 0; offset < targets.size(); offset++) {
                    int index = (start + offset) % targets.size();
                    if (plan[index] == 0) continue;
                    String key = LogisticsModule.targetKey(targets.get(index));
                    int part = transfer(router, state, pass, tank, remotes.get(index), key, TransferDirection.FROM_ROUTER, candidate, plan[index]);
                    moved += part;
                    if (part > 0) next = (index + 1) % targets.size();
                    if (SettingsStore.quarantine(state, key).blocked(now)) {
                        state.putInt("chemical_slot_cursor", candidate.slot() + 1);
                        if (moved > 0) {
                            state.putInt(cursorKey, Allocation.nextFluidCursor(strategy, start, next, moved, targets.size()));
                            storeFairness(state, targets, carry);
                        }
                        return moved;
                    }
                }
                if (moved > 0) {
                    state.putInt(cursorKey, Allocation.nextFluidCursor(strategy, start, next, moved, targets.size()));
                    storeFairness(state, targets, carry);
                    state.putInt("chemical_slot_cursor", candidate.slot() + 1);
                    return moved;
                }
            }
            return 0;
        }

        private int gather(ModularRouterBlockEntity router, CompoundTag state, ChemicalBudget.Pass pass, IChemicalHandler tank,
                           Predicate<ChemicalStack> filter, int limit) {
            var targets = LogisticsModule.orderedTargets(getTargets());
            if (targets.isEmpty()) return 0;
            long now = router.nonNullLevel().getGameTime();
            int start = Math.floorMod(state.getInt("cursor"), targets.size());
            for (int offset = 0; offset < targets.size(); offset++) {
                int index = (start + offset) % targets.size();
                var target = targets.get(index);
                String key = LogisticsModule.targetKey(target);
                if (SettingsStore.quarantine(state, key).blocked(now)) continue;
                var remote = ChemicalTargets.resolve(router, target, false);
                if (remote == null) continue;
                int moved = gatherOrSend(router, state, pass, tank, remote, key, limit, filter, true);
                if (moved > 0) state.putInt("cursor", (index + 1) % targets.size());
                if (moved > 0 || SettingsStore.quarantine(state, key).blocked(now)) return moved;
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
