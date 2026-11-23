package io.github.xieshzai233.routerlogistics.integration;

import java.util.List;
import java.util.function.Predicate;

import io.github.xieshzai233.routerlogistics.RouterLogistics;
import io.github.xieshzai233.routerlogistics.logic.Allocation;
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
import me.desht.modularrouters.logic.settings.RelativeDirection;
import mekanism.api.Action;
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

/** Dedicated chemical modules use MR's ordinary module lifecycle, not mode replacement. */
public class ChemicalModule extends ModuleItem implements ChemicalModuleOptions {
    public enum Variant { ADJACENT, REMOTE, CROSS_DIMENSION, DISTRIBUTION }
    private static final String STATE = "routerlogistics_chemical_state";
    private static final String LOCK = "routerlogistics_chemical_fault";
    private static final int TIMING_COOLDOWN_TICKS = 20;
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
        private int cursor;
        private boolean executing;

        Logic(ModularRouterBlockEntity router, ItemStack stack, Variant variant) {
            super(router, stack);
            this.moduleStack = stack;
            this.variant = variant;
        }

        @Override protected boolean shouldStoreRawFilterItems() { return true; }

        @Override public boolean execute(ModularRouterBlockEntity router) {
            if (!(router.getLevel() instanceof ServerLevel level) || executing) return false;
            var data = moduleStack.getOrDefault(DataComponents.CUSTOM_DATA, CustomData.EMPTY).copyTag();
            if (data.getBoolean(STATE)) return false;
            long now = level.getGameTime();
            if (SettingsStore.blocked(moduleStack, null, now)) return false;
            var installed = router.getBufferItemStack();
            if (ChemicalTankSlot.installed(router) == null) return false;
            var config = moduleStack.getOrDefault(DataComponents.CUSTOM_DATA, CustomData.EMPTY)
                    .copyTag().getCompound(LogisticsModule.CONFIG);
            var state = moduleStack.getOrDefault(DataComponents.CUSTOM_DATA, CustomData.EMPTY)
                    .copyTag().getCompound(STATE);
            ModuleTarget bound = variant == Variant.ADJACENT ? adjacentTarget(router, level) : getTarget();
            if (!conditionGate(router, bound, config, state)) return false;
            if (!timingGate(router, state)) return false;
            var samples = getFilter().getRawStacks().stream().map(ChemicalModule::chemicalFrom)
                    .filter(java.util.Objects::nonNull).toList();
            if (samples.size() != getFilter().getRawStacks().size()) return false;
            Predicate<ChemicalStack> filter = stack -> !stack.isRadioactive()
                    && samples.stream().anyMatch(sample -> ChemicalStack.isSameChemical(sample, stack)) == getFilter().isWhiteList();
            int batchMultiplier = 1 << Math.min(3, getAugmentCount(RouterLogistics.CHEMICAL_TRANSFER_AUGMENT::get));
            int upgrades = router.getUpgradeCount(RouterLogistics.CHEMICAL_TRANSFER_UPGRADE.get());
            int limit = ChemicalBudget.allowance(router,
                    Math.min(4_000, UNIT_RATE * getItemsPerTick(router) * batchMultiplier), upgrades);
            if (limit <= 0) return false;
            executing = true;
            try {
                if (variant == Variant.DISTRIBUTION) {
                    long moved = distribute(router, installed, filter, config, limit);
                    if (moved > 0) ChemicalBudget.commit(router, (int) Math.min(Integer.MAX_VALUE, moved), upgrades);
                    return finish(router, moved > 0);
                }
                var remote = ChemicalTargets.resolve(router, bound, variant == Variant.CROSS_DIMENSION);
                long moved = apply(router, installed, TankChemicalTransfer.move(installed, remote,
                        config.getBoolean("pull"), limit, filter), bound == null ? null : LogisticsModule.targetKey(bound));
                if (moved > 0) ChemicalBudget.commit(router, (int) Math.min(Integer.MAX_VALUE, moved), upgrades);
                return finish(router, moved > 0);
            } finally {
                executing = false;
            }
        }

        /** The adjacent variant has no stored target, so it resolves the block the module faces. */
        private ModuleTarget adjacentTarget(ModularRouterBlockEntity router, ServerLevel level) {
            var facing = getAbsoluteFacing();
            var pos = router.getBlockPos().relative(facing);
            // Reading a block would load its chunk; the target lookup below rejects unloaded positions anyway.
            String translationKey = level.isLoaded(pos) ? level.getBlockState(pos).getBlock().getDescriptionId() : "";
            return new ModuleTarget(GlobalPos.of(level.dimension(), pos), facing.getOpposite(), translationKey);
        }

        private boolean conditionGate(ModularRouterBlockEntity router, ModuleTarget target,
                                      CompoundTag config, CompoundTag state) {
            if (variant == Variant.DISTRIBUTION) return true;
            if (getAugmentCount(RouterLogistics.REMOTE_CONDITION_AUGMENT::get) <= 0) return true;
            var remote = ChemicalTargets.resolve(router, target, variant == Variant.CROSS_DIMENSION);
            if (remote == null) return false;
            long amount = 0;
            try {
                for (int tank = 0; tank < remote.getChemicalTanks(); tank++) {
                    var stack = remote.getChemicalInTank(tank);
                    if (!stack.isEmpty() && !stack.isRadioactive()) amount += stack.getAmount();
                }
            } catch (RuntimeException failure) {
                return false;
            }
            if (getAugmentCount(RouterLogistics.DUAL_THRESHOLD_AUGMENT::get) <= 0) {
                long threshold = Math.max(0, config.getLong("threshold"));
                return config.getBoolean("below") ? amount < threshold : amount >= threshold;
            }
            long low = Math.max(0, config.getLong("low_threshold"));
            long high = Math.max(0, config.getLong("high_threshold"));
            if (high <= low) return false;
            boolean enabled = state.getBoolean("threshold_enabled");
            boolean next = enabled;
            if (amount < low) next = true;
            else if (amount >= high) next = false;
            if (next != enabled) {
                state.putBoolean("threshold_enabled", next);
                CustomData.update(DataComponents.CUSTOM_DATA, moduleStack, data -> data.put(STATE, state.copy()));
                router.setChanged();
            }
            return next;
        }

        private boolean timingGate(ModularRouterBlockEntity router, CompoundTag state) {
            if (getAugmentCount(RouterLogistics.TIMING_AUGMENT::get) <= 0) return true;
            long now = router.nonNullLevel().getGameTime();
            long until = state.getLong("timing_cooldown_until");
            return now >= until;
        }

        private boolean finish(ModularRouterBlockEntity router, boolean moved) {
            if (moved) SettingsStore.storeQuarantine(moduleStack, null, Quarantine.CLEAR);
            if (moved && getAugmentCount(RouterLogistics.TIMING_AUGMENT::get) > 0) {
                // Re-read the live state: distribution updates per-target hysteresis while it runs.
                var current = moduleStack.getOrDefault(DataComponents.CUSTOM_DATA, CustomData.EMPTY).copyTag().getCompound(STATE);
                current.putLong("timing_cooldown_until", router.nonNullLevel().getGameTime() + TIMING_COOLDOWN_TICKS);
                CustomData.update(DataComponents.CUSTOM_DATA, moduleStack, data -> data.put(STATE, current.copy()));
                router.setChanged();
            }
            return moved;
        }

        private long distribute(ModularRouterBlockEntity router, ItemStack installed, Predicate<ChemicalStack> filter,
                                   CompoundTag config, int limit) {
            var targets = LogisticsModule.orderedTargets(getTargets());
            var stored = moduleStack.getOrDefault(DataComponents.CUSTOM_DATA, CustomData.EMPTY).copyTag().getCompound(STATE);
            if (LogisticsModule.pruneThresholds(stored, targets)) {
                CustomData.update(DataComponents.CUSTOM_DATA, moduleStack, data -> data.put(STATE, stored.copy()));
                router.setChanged();
            }
            var remotes = targets.stream().map(target -> ChemicalTargets.resolve(router, target, false)).toList();
            var tank = ChemicalTankSlot.onCopy(installed.copy());
            if (tank == null || remotes.isEmpty()) return 0;
            var chemical = TransferProbe.read("chemical distribution source", () -> {
                for (int slot = 0; slot < tank.getChemicalTanks(); slot++) {
                    var candidate = tank.extractChemical(slot, limit, Action.SIMULATE);
                    if (!candidate.isEmpty() && candidate.getAmount() <= limit && filter.test(candidate)) return candidate;
                }
                return null;
            }, null);
            if (chemical == null) return 0;
            var capacities = new java.util.ArrayList<Allocation.FluidTarget>();
            for (int i = 0; i < targets.size(); i++) {
                IChemicalHandler remote = remotes.get(i);
                int weight = config.getCompound("targets").getCompound(LogisticsModule.targetKey(targets.get(i))).getInt("weight");
                int acceptance = remote == null
                        || SettingsStore.blocked(moduleStack, LogisticsModule.targetKey(targets.get(i)), router.nonNullLevel().getGameTime())
                        || !distributionCondition(router, remote, config, targets.get(i)) ? 0 : TransferProbe.read("chemical distribution target simulation",
                        () -> Math.toIntExact(TankChemicalTransfer.accepted(remote, chemical, Action.SIMULATE)), 0);
                capacities.add(new Allocation.FluidTarget(Math.max(1, weight), acceptance));
            }
            var strategy = switch (config.getInt("strategy")) {
                case 1 -> Allocation.FluidStrategy.WEIGHTED;
                case 2 -> Allocation.FluidStrategy.AVAILABLE_CAPACITY;
                default -> Allocation.FluidStrategy.ROUND_ROBIN;
            };
            int[] plan = Allocation.fluid(capacities, (int) chemical.getAmount(), cursor, strategy);
            int start = Math.floorMod(cursor, remotes.size());
            long moved = 0;
            for (int offset = 0; offset < remotes.size(); offset++) {
                int index = (start + offset) % remotes.size();
                if (plan[index] == 0) continue;
                var current = router.getBufferItemStack();
                var result = TankChemicalTransfer.move(current, remotes.get(index), false, plan[index],
                        stack -> filter.test(stack) && ChemicalStack.isSameChemical(chemical, stack));
                long part = apply(router, current, result, LogisticsModule.targetKey(targets.get(index)));
                if (part > 0) {
                    moved += part;
                    cursor = (index + 1) % remotes.size();
                }
                if (result.fault() != null || result.replacement() != null && router.getBufferItemStack() == current) break;
            }
            return moved;
        }

        private boolean distributionCondition(ModularRouterBlockEntity router, IChemicalHandler remote,
                                              CompoundTag config, me.desht.modularrouters.logic.ModuleTarget target) {
            if (getAugmentCount(RouterLogistics.REMOTE_CONDITION_AUGMENT::get) <= 0) return true;
            long amount = 0;
            try {
                for (int tank = 0; tank < remote.getChemicalTanks(); tank++) {
                    var stack = remote.getChemicalInTank(tank);
                    if (!stack.isEmpty() && !stack.isRadioactive()) amount += stack.getAmount();
                }
            } catch (RuntimeException failure) {
                return false;
            }
            if (getAugmentCount(RouterLogistics.DUAL_THRESHOLD_AUGMENT::get) <= 0) {
                long threshold = Math.max(0, config.getLong("threshold"));
                return config.getBoolean("below") ? amount < threshold : amount >= threshold;
            }
            long low = Math.max(0, config.getLong("low_threshold"));
            long high = Math.max(0, config.getLong("high_threshold"));
            if (high <= low) return false;
            String key = "threshold_" + LogisticsModule.targetKey(target);
            CompoundTag state = moduleStack.getOrDefault(DataComponents.CUSTOM_DATA, CustomData.EMPTY).copyTag().getCompound(STATE);
            boolean enabled = state.getBoolean(key);
            boolean next = enabled;
            if (amount < low) next = true;
            else if (amount >= high) next = false;
            if (next != enabled) {
                state.putBoolean(key, next);
                CustomData.update(DataComponents.CUSTOM_DATA, moduleStack, data -> data.put(STATE, state.copy()));
                router.setChanged();
            }
            return next;
        }

        private long apply(ModularRouterBlockEntity router, ItemStack before, TankChemicalTransfer.Result result,
                           String faultKey) {
            if (result.replacement() != null && router.getBufferItemStack() != before) {
                fault(router, faultKey, Quarantine.Reason.TANK_CHANGED);
                return 0;
            }
            if (result.replacement() != null) router.setBufferItemStack(result.replacement());
            if (result.fault() != null) fault(router, faultKey, Quarantine.Reason.WRITE_THREW);
            return result.moved();
        }

        private void fault(ModularRouterBlockEntity router, String faultKey, Quarantine.Reason reason) {
            SettingsStore.markFault(moduleStack, faultKey, router.nonNullLevel().getGameTime(), reason);
            router.setChanged();
            RouterLogistics.LOGGER.warn("Chemical module paused ({}) at {} after an ambiguous transfer", reason, router.getBlockPos());
        }
    }
}
