package io.github.xieshzai233.routerlogistics.integration;

import java.util.List;
import java.util.function.Predicate;

import io.github.xieshzai233.routerlogistics.RouterLogistics;
import io.github.xieshzai233.routerlogistics.logic.Allocation;
import io.github.xieshzai233.routerlogistics.logic.TransferProbe;
import me.desht.modularrouters.ModularRouters;
import me.desht.modularrouters.block.tile.ModularRouterBlockEntity;
import me.desht.modularrouters.client.render.area.IPositionProvider;
import me.desht.modularrouters.client.util.TintColor;
import me.desht.modularrouters.core.ModItems;
import me.desht.modularrouters.item.module.IRangedModule;
import me.desht.modularrouters.item.module.ITargetedModule;
import me.desht.modularrouters.item.module.ModuleItem;
import me.desht.modularrouters.logic.compiled.CompiledModule;
import me.desht.modularrouters.logic.settings.RelativeDirection;
import mekanism.api.Action;
import mekanism.api.chemical.ChemicalStack;
import mekanism.api.chemical.IChemicalHandler;
import net.minecraft.core.component.DataComponents;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.CustomData;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.level.Level;

/** Dedicated chemical modules use MR's ordinary module lifecycle, not mode replacement. */
public class ChemicalModule extends ModuleItem {
    public enum Variant { ADJACENT, REMOTE, CROSS_DIMENSION, DISTRIBUTION }
    private static final String STATE = "routerlogistics_chemical_state";
    private static final int UNIT_RATE = 250;
    private final Variant variant;

    private ChemicalModule(Variant variant) {
        super(ModItems.moduleProps(), (router, stack) -> new Logic(router, stack, variant));
        this.variant = variant;
    }

    public static final class Adjacent extends ChemicalModule {
        public Adjacent() { super(Variant.ADJACENT); }
        @Override public boolean isDirectional() { return true; }
        @Override public boolean isValidTarget(UseOnContext context) {
            return context.getLevel().isLoaded(context.getClickedPos()) && TransferProbe.read("chemical adjacent target",
                    () -> context.getLevel().getCapability(ChemicalTankSlot.BLOCK, context.getClickedPos(),
                            context.getClickedFace()) != null, false);
        }
    }

    public static ChemicalModule adjacent() { return new Adjacent(); }
    public Variant variant() { return variant; }
    @Override public TintColor getItemTint() { return TintColor.WHITE; }
    @Override public int getEnergyCost(ItemStack stack) { return 0; }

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
            return context.getLevel().isLoaded(context.getClickedPos()) && TransferProbe.read("chemical module binding",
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
            if (!(router.getLevel() instanceof ServerLevel) || executing) return false;
            if (moduleStack.getOrDefault(DataComponents.CUSTOM_DATA, CustomData.EMPTY).copyTag().getBoolean(STATE)) return false;
            var installed = router.getBufferItemStack();
            if (ChemicalTankSlot.installed(router) == null) return false;
            var config = moduleStack.getOrDefault(DataComponents.CUSTOM_DATA, CustomData.EMPTY)
                    .copyTag().getCompound(LogisticsModule.CONFIG);
            var samples = getFilter().getRawStacks().stream().map(ChemicalModule::chemicalFrom)
                    .filter(java.util.Objects::nonNull).toList();
            if (samples.size() != getFilter().getRawStacks().size()) return false;
            Predicate<ChemicalStack> filter = stack -> !stack.isRadioactive()
                    && samples.stream().anyMatch(sample -> ChemicalStack.isSameChemical(sample, stack)) == getFilter().isWhiteList();
            int limit = UNIT_RATE * getItemsPerTick(router);
            executing = true;
            try {
                if (variant == Variant.DISTRIBUTION) return distribute(router, installed, filter, config, limit);
                var remote = ChemicalTargets.resolve(router, getTarget(), variant == Variant.CROSS_DIMENSION);
                return apply(router, installed, TankChemicalTransfer.move(installed, remote,
                        config.getBoolean("pull"), limit, filter)) > 0;
            } finally {
                executing = false;
            }
        }

        private boolean distribute(ModularRouterBlockEntity router, ItemStack installed, Predicate<ChemicalStack> filter,
                                   CompoundTag config, int limit) {
            var targets = LogisticsModule.orderedTargets(getTargets());
            var remotes = targets.stream().map(target -> ChemicalTargets.resolve(router, target, false)).toList();
            var tank = ChemicalTankSlot.onCopy(installed.copy());
            if (tank == null || remotes.isEmpty()) return false;
            var chemical = TransferProbe.read("chemical distribution source", () -> {
                for (int slot = 0; slot < tank.getChemicalTanks(); slot++) {
                    var candidate = tank.extractChemical(slot, limit, Action.SIMULATE);
                    if (!candidate.isEmpty() && candidate.getAmount() <= limit && filter.test(candidate)) return candidate;
                }
                return null;
            }, null);
            if (chemical == null) return false;
            var capacities = new java.util.ArrayList<Allocation.FluidTarget>();
            for (int i = 0; i < targets.size(); i++) {
                IChemicalHandler remote = remotes.get(i);
                int weight = config.getCompound("targets").getCompound(LogisticsModule.targetKey(targets.get(i))).getInt("weight");
                int acceptance = remote == null ? 0 : TransferProbe.read("chemical distribution target simulation",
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
            boolean moved = false;
            for (int offset = 0; offset < remotes.size(); offset++) {
                int index = (start + offset) % remotes.size();
                if (plan[index] == 0) continue;
                var current = router.getBufferItemStack();
                var result = TankChemicalTransfer.move(current, remotes.get(index), false, plan[index],
                        stack -> filter.test(stack) && ChemicalStack.isSameChemical(chemical, stack));
                if (apply(router, current, result) > 0) {
                    moved = true;
                    cursor = (index + 1) % remotes.size();
                }
                if (result.fault() != null || result.replacement() != null && router.getBufferItemStack() == current) break;
            }
            return moved;
        }

        private long apply(ModularRouterBlockEntity router, ItemStack before, TankChemicalTransfer.Result result) {
            if (result.replacement() != null && router.getBufferItemStack() != before) {
                lock(router, new IllegalStateException("The installed tank changed during an external transfer"));
                return 0;
            }
            if (result.replacement() != null) router.setBufferItemStack(result.replacement());
            if (result.fault() != null) lock(router, result.fault());
            return result.moved();
        }

        private void lock(ModularRouterBlockEntity router, RuntimeException fault) {
            CustomData.update(DataComponents.CUSTOM_DATA, moduleStack, data -> data.putBoolean(STATE, true));
            router.setChanged();
            RouterLogistics.LOGGER.error("Chemical module stopped after an ambiguous transfer at {}", router.getBlockPos(), fault);
        }
    }
}
