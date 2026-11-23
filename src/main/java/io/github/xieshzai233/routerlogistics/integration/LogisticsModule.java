package io.github.xieshzai233.routerlogistics.integration;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.function.Supplier;

import io.github.xieshzai233.routerlogistics.RouterLogistics;
import io.github.xieshzai233.routerlogistics.logic.Allocation;
import io.github.xieshzai233.routerlogistics.logic.ControlSequence;
import io.github.xieshzai233.routerlogistics.logic.FluidPass;
import io.github.xieshzai233.routerlogistics.logic.InventoryCondition;
import io.github.xieshzai233.routerlogistics.logic.Quarantine;
import io.github.xieshzai233.routerlogistics.logic.TransferProbe;
import io.github.xieshzai233.routerlogistics.logic.TransferSettlement.Stage;
import io.github.xieshzai233.routerlogistics.logic.SettingSpec;
import me.desht.modularrouters.api.matching.IItemMatcher;
import me.desht.modularrouters.api.matching.IModuleFlags;
import me.desht.modularrouters.logic.filter.matchers.FluidMatcher;
import net.minecraft.core.HolderLookup;
import net.minecraft.world.level.material.Fluid;
import net.neoforged.neoforge.fluids.FluidUtil;
import me.desht.modularrouters.block.tile.ModularRouterBlockEntity;
import me.desht.modularrouters.client.util.TintColor;
import me.desht.modularrouters.core.ModItems;
import me.desht.modularrouters.item.module.SenderModule2;
import me.desht.modularrouters.logic.ModuleTarget;
import me.desht.modularrouters.logic.compiled.CompiledModule;
import me.desht.modularrouters.logic.settings.TransferDirection;
import net.minecraft.ChatFormatting;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.item.component.CustomData;
import net.minecraft.world.item.context.UseOnContext;
import net.neoforged.neoforge.capabilities.Capabilities;
import net.neoforged.neoforge.fluids.FluidStack;
import net.neoforged.neoforge.fluids.capability.IFluidHandler;

/** Timing control and ordinary-fluid distribution, both on the stock module lifecycle. */
public final class LogisticsModule extends SenderModule2 {
    public enum Kind { TIMER, FLUID }
    static final String CONFIG = "routerlogistics_config";
    static final String STATE = "routerlogistics_state";
    private final Kind kind;

    public LogisticsModule(Kind kind) {
        super(ModItems.moduleProps(), (router, stack) -> new Logic(router, stack, kind));
        this.kind = kind;
    }

    public Kind kind() { return kind; }

    @Override public IItemMatcher getFilterItemMatcher(ItemStack stack) {
        var itemMatcher = super.getFilterItemMatcher(stack);
        if (FluidUtil.getFluidContained(stack).filter(fluid -> !fluid.isEmpty()).isEmpty()) return itemMatcher;
        var fluidMatcher = new FluidMatcher(stack);
        return new IItemMatcher() {
            @Override public boolean matchItem(ItemStack candidate, IModuleFlags flags, HolderLookup.Provider lookup) {
                return itemMatcher.matchItem(candidate, flags, lookup);
            }
            @Override public boolean matchFluid(Fluid fluid, IModuleFlags flags, HolderLookup.Provider lookup) {
                return itemMatcher.matchFluid(fluid, flags, lookup) || fluidMatcher.matchFluid(fluid, flags, lookup);
            }
        };
    }

    @Override public TintColor getItemTint() { return TintColor.WHITE; }

    @Override public void appendHoverText(ItemStack stack, Item.TooltipContext context, List<Component> lines, TooltipFlag flag) {
        super.appendHoverText(stack, context, lines, flag);
        if (kind != Kind.FLUID) return;
        var state = SettingsStore.state(stack);
        if (!FluidRemainder.canRun(stack.getCount())) {
            lines.add(Component.translatable("item.routerlogistics.fluid_distribution_module.single_only").withStyle(ChatFormatting.YELLOW));
        }
        addFluidNote(lines, state, FluidRemainder.LEGACY, "legacy_balance");
        addFluidNote(lines, state, FluidRemainder.RETURN_ONLY, "return_balance");
    }

    private static void addFluidNote(List<Component> lines, CompoundTag state, String key, String label) {
        var sample = state.getCompound(key);
        if (!sample.isEmpty()) {
            lines.add(Component.translatable("item.routerlogistics.fluid_distribution_module." + label,
                    sample.getInt("amount"), sample.getString("id")).withStyle(ChatFormatting.YELLOW));
        }
    }

    @Override public int getEnergyCost(ItemStack stack) {
        var costs = me.desht.modularrouters.config.ConfigHolder.common.energyCosts;
        return kind == Kind.FLUID ? costs.fluidModule2EnergyCost.get() : costs.detectorModuleEnergyCost.get();
    }

    @Override public int getMaxTargets() { return kind == Kind.TIMER ? 1 : 8; }

    @Override public net.minecraft.world.inventory.MenuType<? extends me.desht.modularrouters.container.ModuleMenu> getMenuType() {
        return RouterLogistics.LOGISTICS_MENU.get();
    }

    @Override public boolean isValidTarget(UseOnContext context) {
        var level = context.getLevel();
        var pos = context.getClickedPos();
        var face = context.getClickedFace();
        if (!level.isLoaded(pos)) return false;
        return TransferProbe.read("logistics target binding", () -> kind == Kind.TIMER
                ? level.getCapability(Capabilities.ItemHandler.BLOCK, pos, face) != null
                        || level.getCapability(Capabilities.FluidHandler.BLOCK, pos, face) != null
                : level.getCapability(Capabilities.FluidHandler.BLOCK, pos, face) != null, false);
    }

    public static List<ModuleTarget> orderedTargets(java.util.Collection<ModuleTarget> targets) {
        return targets.stream().sorted(Comparator.comparingLong((ModuleTarget target) -> target.gPos.pos().asLong())
                .thenComparingInt(target -> target.face == null ? -1 : target.face.ordinal())).toList();
    }

    public static String targetKey(ModuleTarget target) {
        return target.gPos.dimension().location() + "/" + target.gPos.pos().asLong()
                + "/" + (target.face == null ? "none" : target.face.getName());
    }

    private static final class Logic extends CompiledModule {
        private final ItemStack moduleStack;
        private final Kind kind;
        private long lastTick = -1;
        private boolean executing;

        Logic(ModularRouterBlockEntity router, ItemStack stack, Kind kind) {
            super(router, stack);
            this.moduleStack = stack;
            this.kind = kind;
        }

        @Override public boolean shouldExecute() {
            if (super.shouldExecute()) return true;
            if (kind == Kind.TIMER) return me.desht.modularrouters.item.module.ITargetedModule
                    .getTargets(moduleStack, false).isEmpty();
            return FluidRemainder.canReturn(moduleStack.getCount(), moduleStack.getMaxStackSize(), SettingsStore.state(moduleStack));
        }

        @Override public void onCompiled(ModularRouterBlockEntity router) {
            super.onCompiled(router);
            if (kind == Kind.TIMER) router.setAllowRedstoneEmission(true);
        }

        @Override public void cleanup(ModularRouterBlockEntity router) {
            super.cleanup(router);
            if (kind != Kind.TIMER) return;
            var installed = router.getModules();
            for (int slot = 0; slot < installed.getSlots(); slot++) {
                var item = installed.getStackInSlot(slot).getItem();
                if (item instanceof LogisticsModule module && module.kind() == Kind.TIMER
                        || item instanceof me.desht.modularrouters.item.module.DetectorModule) return;
            }
            // Modular Routers recompiles even in pulse mode. Drop the capability and notify now,
            // rather than waiting for a future module execution to clear the weak timer output.
            router.setAllowRedstoneEmission(false);
            router.nonNullLevel().updateNeighborsAt(router.getBlockPos(), router.getBlockState().getBlock());
        }

        @Override public boolean execute(ModularRouterBlockEntity router) {
            if (executing || !(router.getLevel() instanceof ServerLevel level)) return false;
            if (kind == Kind.FLUID && !FluidRemainder.canRun(moduleStack.getCount())) return false;
            var tag = moduleStack.getOrDefault(DataComponents.CUSTOM_DATA, CustomData.EMPTY).copyTag();
            CompoundTag config = tag.getCompound(CONFIG);
            CompoundTag state = tag.getCompound(STATE).copy();
            long now = level.getGameTime();
            if (SettingsStore.blocked(moduleStack, null, now)) return false;
            if (hasAugment(RouterLogistics.TIMING_AUGMENT::get) && now < state.getLong("timing_cooldown_until")) {
                return false;
            }
            if (!TransferJournal.hasRoom(state)) return false;
            executing = true;
            try {
                if (kind == Kind.FLUID && state.contains(FluidRemainder.RETURN_ONLY)) {
                    if (FluidRemainder.canReturn(moduleStack.getCount(), moduleStack.getMaxStackSize(), state)) {
                        returnRemainder(router, level, state);
                    }
                    return false; // No remote work or success cooldown while settling a local return.
                }
                boolean moved = kind == Kind.TIMER
                        ? timer(router, level, config, state)
                        : config.getBoolean("pull") ? gatherFluid(router, level, config, state)
                        : distributeFluid(router, level, config, state);
                if (moved && hasAugment(RouterLogistics.TIMING_AUGMENT::get)) {
                    state.putLong("timing_cooldown_until", now + SettingsStore.read(config, "cooldown", 20));
                }
                return moved;
            } finally {
                if (!state.equals(tag.getCompound(STATE))) {
                    SettingsStore.saveState(moduleStack, state);
                    router.setChanged();
                }
                executing = false;
            }
        }

        private boolean hasAugment(Supplier<net.minecraft.world.item.Item> augment) {
            return getAugmentCount(augment) > 0;
        }

        private InventoryCondition.Outcome evaluateCondition(ServerLevel level, ModuleTarget target, CompoundTag config) {
            if (target == null) return InventoryCondition.Outcome.UNAVAILABLE;
            var observation = config.getBoolean("measure_fluid")
                    ? RemoteInventory.fluids(level, target, stack -> getFilter().isEmpty() || getFilter().testFluid(stack.getFluid()))
                    : RemoteInventory.items(level, target, stack -> getFilter().isEmpty() || getFilter().test(stack));
            var comparison = SettingsStore.readBelow(config) ? InventoryCondition.Comparison.BELOW : InventoryCondition.Comparison.AT_LEAST;
            long threshold = SettingsStore.read(config, SettingSpec.THRESHOLD);
            return new InventoryCondition(comparison, threshold).evaluate(observation);
        }

        private boolean timer(ModularRouterBlockEntity router, ServerLevel level, CompoundTag config, CompoundTag state) {
            long now = level.getGameTime();
            long elapsed = lastTick < 0 ? 0 : Math.min(Math.max(1, router.getTickRate()), Math.max(0, now - lastTick));
            lastTick = now;
            var timings = new ControlSequence.Timings(bound(config, "delay", 20), bound(config, "cooldown", 20));
            long revision = config.getLong("revision");
            var branch = state.getInt("pending");
            var previous = new ControlSequence.State(state.getLong("revision"), switch (branch) {
                case 1 -> ControlSequence.Branch.ON_MATCH;
                case 2 -> ControlSequence.Branch.ON_NO_MATCH;
                default -> null;
            }, Math.max(0, state.getLong("remaining_ticks")));
            var target = getTarget();
            boolean boundTarget = !me.desht.modularrouters.item.module.ITargetedModule.getTargets(moduleStack, false).isEmpty();
            var observed = target != null ? evaluateCondition(level, target, config)
                    : boundTarget ? InventoryCondition.Outcome.UNAVAILABLE : InventoryCondition.Outcome.MATCH;
            var tick = ControlSequence.evaluate(previous, revision, timings, elapsed, observed);
            boolean ready = tick.status() == ControlSequence.Status.READY;
            var next = ready ? ControlSequence.complete(tick, timings) : tick.state();
            state.putLong("revision", next.revision());
            state.putLong("remaining_ticks", next.remainingTicks());
            state.putInt("pending", next.pending() == null ? 0 : next.pending() == ControlSequence.Branch.ON_MATCH ? 1 : 2);
            if (ready) {
                var side = tick.readyBranch() == ControlSequence.Branch.ON_MATCH
                        ? me.desht.modularrouters.logic.settings.RelativeDirection.LEFT
                        : me.desht.modularrouters.logic.settings.RelativeDirection.RIGHT;
                router.emitRedstone(side, 15, me.desht.modularrouters.item.module.DetectorModule.SignalType.WEAK);
            }
            return ready;
        }

        private List<ModuleTarget> orderedTargets() {
            return LogisticsModule.orderedTargets(getTargets());
        }

        private boolean available(ModularRouterBlockEntity router, ServerLevel level, ModuleTarget target) {
            return target.isSameWorld(level) && !target.gPos.pos().equals(router.getBlockPos()) && level.isLoaded(target.gPos.pos());
        }

        private static final String FAIRNESS = "allocation_fairness";

        private String fairSignature(Allocation.FluidStrategy strategy, List<ModuleTarget> targets,
                                    List<FluidDistribution.Target> ports) {
            var value = new StringBuilder(strategy.name());
            for (int i = 0; i < targets.size(); i++) {
                value.append('|').append(targetKey(targets.get(i))).append('=').append(ports.get(i).weight());
            }
            return value.toString();
        }

        private long[] fairnessCarry(CompoundTag state, List<ModuleTarget> targets) {
            var stored = state.getCompound(FAIRNESS);
            long[] carry = new long[targets.size()];
            for (int i = 0; i < targets.size(); i++) carry[i] = stored.getLong(targetKey(targets.get(i)));
            return carry;
        }

        private void storeFairness(CompoundTag state, List<ModuleTarget> targets, long[] carry) {
            var stored = new CompoundTag();
            for (int i = 0; i < targets.size(); i++) {
                if (carry[i] != 0) stored.putLong(targetKey(targets.get(i)), carry[i]);
            }
            if (stored.isEmpty()) state.remove(FAIRNESS);
            else state.put(FAIRNESS, stored);
        }

        private boolean distributeFluid(ModularRouterBlockEntity router, ServerLevel level, CompoundTag config, CompoundTag state) {
            var direction = TransferDirection.FROM_ROUTER;
            int limit = FluidPass.allowance(bound(config, "transfer_limit", 250),
                    router.getCurrentFluidTransferAllowance(direction));
            if (limit == 0) return false;
            var bound = orderedTargets();
            var targets = new ArrayList<FluidDistribution.Target>();
            long now = level.getGameTime();
            for (var target : bound) {
                String key = targetKey(target);
                int weight = Math.max(1, bound(config.getCompound("targets").getCompound(key), "weight", 1));
                targets.add(new FluidDistribution.Target(available(router, level, target)
                        && !SettingsStore.quarantine(state, key).blocked(now)
                        ? TransferProbe.read("fluid target capability", () -> target.getFluidHandler().orElse(null), null) : null, weight));
            }
            var item = TransferProbe.read("fluid source capability",
                    () -> router.getBufferCapability(Capabilities.FluidHandler.ITEM), null);
            if (item == null) return false;
            var source = FluidTransfer.buffer(router, item);
            var strategy = strategy(config);
            String cursorKey = strategy == Allocation.FluidStrategy.ROUND_ROBIN ? "cursor" : "fair_cursor";
            String fairnessSignature = fairSignature(strategy, bound, targets);
            if (!fairnessSignature.equals(state.getString("fairness_signature"))) {
                state.remove(FAIRNESS);
                state.putString("fairness_signature", fairnessSignature);
            }
            int cursor = state.getInt(cursorKey);
            long[] carry = fairnessCarry(state, bound);
            var offered = FluidTransfer.sample(source, limit, this::allowsFluid,
                    batch -> FluidDistribution.plannedAmount(batch, targets, cursor, strategy, carry));
            if (offered.isEmpty() || !FluidRemainder.canRun(moduleStack.getCount())) return false;

            var lookup = level.registryAccess();
            var template = TransferProbe.read("fluid remainder encoding", () ->
                    offered.saveOptional(lookup) instanceof CompoundTag encoded && !encoded.isEmpty() ? encoded : null, null);
            if (template == null) {
                SettingsStore.markFault(state, null, level.getGameTime(), Quarantine.Reason.WRITE_THREW);
                return false;
            }
            var origin = TransferJournal.origin(router);
            // Make a single active module unstackable without invalidating existing multi-item stacks on load.
            if (moduleStack.getMaxStackSize() != 1) {
                moduleStack.set(DataComponents.MAX_STACK_SIZE, 1);
                router.setChanged();
            }
            FluidStack escrow = null;
            try {
                escrow = java.util.Objects.requireNonNull(source.drain(offered.copy(), IFluidHandler.FluidAction.EXECUTE), "Null fluid drain");
                if (escrow.isEmpty()) return false;
                if (escrow.getAmount() > offered.getAmount() || !FluidStack.isSameFluidSameComponents(escrow, offered)) {
                    throw new IllegalStateException("Source returned a different fluid or too much");
                }
            } catch (RuntimeException fault) {
                var entry = TransferJournal.fault(router, state, origin, null, null, direction, "fluid", Stage.DRAIN_UNKNOWN,
                        () -> template, offered.getAmount(), fault);
                entry.putString("candidate_targets", bound.stream().map(LogisticsModule::targetKey).collect(java.util.stream.Collectors.joining(", ")));
                entry.putLong("requested", offered.getAmount());
                if (escrow != null) {
                    entry.putString("observed_fluid", BuiltInRegistries.FLUID.getKey(escrow.getFluid()).toString());
                    entry.putInt("observed_amount", escrow.getAmount());
                }
                entry.putLong("delivered", 0);
                return false;
            }
            storeReturnAmount(state, template, escrow.getAmount());
            var result = FluidDistribution.distribute(escrow, targets, limit, cursor, strategy, carry);
            storeReturnAmount(state, template, result.remaining().getAmount());
            state.putInt(cursorKey, result.nextTarget());
            if (result.moved() > 0) storeFairness(state, bound, carry);
            for (int index : result.confirmedTargets()) {
                if (index >= 0 && index < bound.size()) {
                    SettingsStore.storeQuarantine(state, targetKey(bound.get(index)), Quarantine.CLEAR);
                }
            }
            int charge = result.moved() + result.uncertainOffer();
            if (charge > 0) router.transferredFluid(charge, direction);
            if (result.mustLock()) {
                String key = targetKey(bound.get(result.uncertainTarget()));
                var entry = TransferJournal.fault(router, state, origin, key, key, direction, "fluid", Stage.DELIVERY_UNKNOWN,
                        () -> sampleWithAmount(template, result.uncertainOffer()), result.uncertainOffer(), result.fault());
                entry.putString("request_fluid", BuiltInRegistries.FLUID.getKey(offered.getFluid()).toString());
                entry.putInt("request_amount", offered.getAmount());
                entry.putString("drained_fluid", BuiltInRegistries.FLUID.getKey(escrow.getFluid()).toString());
                entry.putInt("drained_amount", escrow.getAmount());
                entry.putLong("extracted", escrow.getAmount());
                entry.putLong("delivered", result.moved());
                entry.putLong("refunded", 0);
            }
            return result.moved() > 0;
        }

        private static CompoundTag sampleWithAmount(CompoundTag template, int amount) {
            if (amount <= 0) return new CompoundTag();
            var copy = template.copy();
            copy.putInt("amount", amount);
            return copy;
        }

        private static void storeReturnAmount(CompoundTag state, CompoundTag template, int amount) {
            FluidRemainder.store(state, sampleWithAmount(template, amount));
        }

        /** Refunds only confirmed remainder to the router buffer, independent of user routing settings. */
        private void returnRemainder(ModularRouterBlockEntity router, ServerLevel level, CompoundTag state) {
            var lookup = level.registryAccess();
            var encoded = state.getCompound(FluidRemainder.RETURN_ONLY);
            var balance = TransferProbe.read("fluid remainder decoding", () -> FluidStack.parseOptional(lookup, encoded), FluidStack.EMPTY);
            if (balance.isEmpty()) {
                SettingsStore.markFault(state, null, level.getGameTime(), Quarantine.Reason.WRITE_THREW);
                RouterLogistics.LOGGER.warn("Unreadable fluid return balance at {}", router.getBlockPos());
                return;
            }
            var item = TransferProbe.read("fluid refund capability",
                    () -> router.getBufferCapability(Capabilities.FluidHandler.ITEM), null);
            if (item == null) return;
            var buffer = FluidTransfer.buffer(router, item);
            CompoundTag[] origin = new CompoundTag[1];
            var result = FluidPass.refund(balance.getAmount(),
                    amount -> buffer.fill(balance.copyWithAmount(amount), IFluidHandler.FluidAction.SIMULATE),
                    amount -> buffer.fill(balance.copyWithAmount(amount), IFluidHandler.FluidAction.EXECUTE),
                    () -> {
                        origin[0] = TransferJournal.origin(router);
                    });
            storeReturnAmount(state, encoded, result.remaining());
            if (result.fault() != null && result.uncertainOffer() > 0) {
                var entry = TransferJournal.fault(router, state, origin[0], null, null, TransferDirection.FROM_ROUTER, "fluid", Stage.REFUND_UNKNOWN,
                        () -> sampleWithAmount(encoded, result.uncertainOffer()), result.uncertainOffer(), result.fault());
                entry.putLong("requested", result.uncertainOffer());
            } else if (result.fault() != null) {
                SettingsStore.markFault(state, null, level.getGameTime(), Quarantine.Reason.WRITE_THREW);
                RouterLogistics.LOGGER.error("Fluid refund stopped before mutation because bounded evidence could not be captured at {}", router.getBlockPos());
            }
        }

        /** Pulls fluid from bound targets into the buffer container, one target per pass. */
        private boolean gatherFluid(ModularRouterBlockEntity router, ServerLevel level, CompoundTag config, CompoundTag state) {
            var direction = TransferDirection.TO_ROUTER;
            int limit = FluidPass.allowance(bound(config, "transfer_limit", 250),
                    router.getCurrentFluidTransferAllowance(direction));
            if (limit == 0) return false;
            var item = TransferProbe.read("fluid destination capability",
                    () -> router.getBufferCapability(Capabilities.FluidHandler.ITEM), null);
            if (item == null) return false;
            var destination = FluidTransfer.buffer(router, item);
            var targets = orderedTargets();
            if (targets.isEmpty()) return false;
            int start = Math.floorMod(state.getInt("cursor"), targets.size());
            long now = level.getGameTime();
            for (int offset = 0; offset < targets.size(); offset++) {
                int index = (start + offset) % targets.size();
                var target = targets.get(index);
                String key = targetKey(target);
                if (!available(router, level, target) || SettingsStore.quarantine(state, key).blocked(now)) continue;
                var source = TransferProbe.read("fluid source capability", () -> target.getFluidHandler().orElse(null), null);
                if (source == null) continue;
                int moved = FluidTransfer.move(router, state, key, key, direction, source, destination, limit, this::allowsFluid);
                boolean faulted = SettingsStore.quarantine(state, key).blocked(now);
                if (moved > 0) {
                    state.putInt("cursor", (index + 1) % targets.size());
                    if (!faulted) SettingsStore.storeQuarantine(state, key, Quarantine.CLEAR);
                    return true;
                }
                if (faulted) return false;
            }
            return false;
        }

        private Allocation.FluidStrategy strategy(CompoundTag config) {
            return switch (config.getInt("strategy")) {
                case 1 -> Allocation.FluidStrategy.WEIGHTED;
                case 2 -> Allocation.FluidStrategy.AVAILABLE_CAPACITY;
                default -> Allocation.FluidStrategy.ROUND_ROBIN;
            };
        }

        private boolean allowsFluid(FluidStack stack) {
            return TransferProbe.read("fluid module filter", () -> getFilter().testFluid(stack.getFluid()), false);
        }

        private static int bound(CompoundTag config, String key, int fallback) {
            return config.contains(key) ? Math.max(0, Math.min(1_000_000, config.getInt(key))) : fallback;
        }
    }
}
