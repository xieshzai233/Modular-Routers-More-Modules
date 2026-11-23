package io.github.xieshzai233.routerlogistics.integration;

import java.util.ArrayList;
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
        private int cursor;
        private boolean executing;

        Logic(ModularRouterBlockEntity router, ItemStack stack, Variant variant) {
            super(router, stack);
            this.moduleStack = stack;
            this.variant = variant;
        }

        @Override protected boolean shouldStoreRawFilterItems() { return true; }

        @Override public void onCompiled(ModularRouterBlockEntity router) {
            super.onCompiled(router);
            SettingsStore.clearFaults(moduleStack);
        }

        @Override public boolean execute(ModularRouterBlockEntity router) {
            if (!(router.getLevel() instanceof ServerLevel level) || executing) return false;
            var data = moduleStack.getOrDefault(DataComponents.CUSTOM_DATA, CustomData.EMPTY).copyTag();
            long now = level.getGameTime();
            if (SettingsStore.blocked(moduleStack, null, now)) return false;
            var installed = router.getBufferItemStack();
            var tank = ChemicalTankSlot.installed(router);
            if (tank == null) return false;
            var config = SettingsStore.config(moduleStack);
            var state = data.getCompound(STATE);
            if (getAugmentCount(RouterLogistics.TIMING_AUGMENT::get) > 0
                    && now < state.getLong("timing_cooldown_until")) return false;
            ModuleTarget bound = variant == Variant.ADJACENT ? adjacentTarget(router, level) : getTarget();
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
            boolean pull = config.getBoolean("pull");
            executing = true;
            try {
                long moved;
                if (variant == Variant.DISTRIBUTION) {
                    moved = pull ? gather(router, tank, filter, limit) : distribute(router, tank, filter, config, limit);
                } else {
                    if (bound != null && SettingsStore.blocked(moduleStack, LogisticsModule.targetKey(bound), now)) return false;
                    var remote = ChemicalTargets.resolve(router, bound, variant == Variant.CROSS_DIMENSION);
                    if (remote == null) return false;
                    moved = pull ? transfer(router, remote, tank, bound, limit, filter)
                            : transfer(router, tank, remote, bound, limit, filter);
                }
                if (moved > 0) {
                    // The tank lives in the buffer slot; mark the router so the new contents are saved.
                    router.setChanged();
                    ChemicalBudget.commit(router, (int) Math.min(Integer.MAX_VALUE, moved), upgrades);
                    SettingsStore.storeQuarantine(moduleStack, null, Quarantine.CLEAR);
                    if (getAugmentCount(RouterLogistics.TIMING_AUGMENT::get) > 0) {
                        var live = moduleStack.getOrDefault(DataComponents.CUSTOM_DATA, CustomData.EMPTY)
                                .copyTag().getCompound(STATE);
                        live.putLong("timing_cooldown_until", now + SettingsStore.read(config, "cooldown", TIMING_COOLDOWN_TICKS));
                        CustomData.update(DataComponents.CUSTOM_DATA, moduleStack, tag -> tag.put(STATE, live.copy()));
                        router.setChanged();
                    }
                }
                return moved > 0;
            } finally {
                executing = false;
            }
        }

        private long transfer(ModularRouterBlockEntity router, IChemicalHandler source, IChemicalHandler dest,
                              ModuleTarget target, int limit, Predicate<ChemicalStack> filter) {
            String key = target == null ? null : LogisticsModule.targetKey(target);
            var result = ChemicalTransfer.move(source, dest, limit, filter);
            if (result.fault() != null) {
                SettingsStore.markFault(moduleStack, key, router.nonNullLevel().getGameTime(), Quarantine.Reason.WRITE_THREW);
                router.setChanged();
                return result.moved().isEmpty() ? 0 : result.moved().getAmount();
            }
            if (result.success() && key != null) SettingsStore.storeQuarantine(moduleStack, key, Quarantine.CLEAR);
            return result.moved().isEmpty() ? 0 : result.moved().getAmount();
        }

        private long distribute(ModularRouterBlockEntity router, IChemicalHandler tank, Predicate<ChemicalStack> filter,
                                CompoundTag config, int limit) {
            var targets = LogisticsModule.orderedTargets(getTargets());
            if (targets.isEmpty()) return 0;
            var sample = ChemicalTransfer.sample(tank, limit, filter);
            if (sample.isEmpty()) return 0;
            long now = router.nonNullLevel().getGameTime();
            var capacities = new ArrayList<Allocation.FluidTarget>();
            var remotes = new ArrayList<IChemicalHandler>();
            for (var target : targets) {
                String key = LogisticsModule.targetKey(target);
                var remote = ChemicalTargets.resolve(router, target, false);
                remotes.add(remote);
                int acceptance = remote == null || SettingsStore.blocked(moduleStack, key, now) ? 0
                        : TransferProbe.read("chemical distribution simulation",
                                () -> (int) Math.min(Integer.MAX_VALUE,
                                        sample.getAmount() - remote.insertChemical(sample.copy(), mekanism.api.Action.SIMULATE).getAmount()), 0);
                int weight = Math.max(1, config.getCompound("targets").getCompound(key).getInt("weight"));
                capacities.add(new Allocation.FluidTarget(weight, acceptance));
            }
            var strategy = switch (config.getInt("strategy")) {
                case 1 -> Allocation.FluidStrategy.WEIGHTED;
                case 2 -> Allocation.FluidStrategy.AVAILABLE_CAPACITY;
                default -> Allocation.FluidStrategy.ROUND_ROBIN;
            };
            int[] plan = Allocation.fluid(capacities, (int) Math.min(Integer.MAX_VALUE, sample.getAmount()), cursor, strategy);
            long moved = 0;
            int start = Math.floorMod(cursor, targets.size());
            for (int offset = 0; offset < targets.size(); offset++) {
                int index = (start + offset) % targets.size();
                if (plan[index] == 0) continue;
                var target = targets.get(index);
                long part = transfer(router, tank, remotes.get(index), target, plan[index], filter);
                moved += part;
                if (part > 0) cursor = (index + 1) % targets.size();
                else if (remotes.get(index) != null && SettingsStore.blocked(moduleStack, LogisticsModule.targetKey(target), now)) break;
            }
            return moved;
        }

        private long gather(ModularRouterBlockEntity router, IChemicalHandler tank, Predicate<ChemicalStack> filter, int limit) {
            var targets = LogisticsModule.orderedTargets(getTargets());
            if (targets.isEmpty()) return 0;
            long now = router.nonNullLevel().getGameTime();
            int start = Math.floorMod(cursor, targets.size());
            for (int offset = 0; offset < targets.size(); offset++) {
                int index = (start + offset) % targets.size();
                var target = targets.get(index);
                if (SettingsStore.blocked(moduleStack, LogisticsModule.targetKey(target), now)) continue;
                var remote = ChemicalTargets.resolve(router, target, false);
                if (remote == null) continue;
                long moved = transfer(router, remote, tank, target, limit, filter);
                if (moved > 0) {
                    cursor = (index + 1) % targets.size();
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
