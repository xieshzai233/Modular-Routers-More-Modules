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
import me.desht.modularrouters.block.tile.ModularRouterBlockEntity;
import me.desht.modularrouters.client.util.TintColor;
import me.desht.modularrouters.core.ModItems;
import me.desht.modularrouters.item.module.SenderModule2;
import me.desht.modularrouters.logic.ModuleTarget;
import me.desht.modularrouters.logic.compiled.CompiledModule;
import me.desht.modularrouters.logic.settings.TransferDirection;
import net.minecraft.core.component.DataComponents;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.item.ItemStack;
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

    @Override public TintColor getItemTint() { return TintColor.WHITE; }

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

        Logic(ModularRouterBlockEntity router, ItemStack stack, Kind kind) {
            super(router, stack);
            this.moduleStack = stack;
            this.kind = kind;
        }

        @Override public boolean shouldExecute() {
            if (kind == Kind.TIMER && me.desht.modularrouters.item.module.ITargetedModule
                    .getTargets(moduleStack, false).isEmpty()) return true;
            return super.shouldExecute();
        }

        @Override public void onCompiled(ModularRouterBlockEntity router) {
            super.onCompiled(router);
            SettingsStore.clearFaults(moduleStack);
            if (kind == Kind.TIMER) router.setAllowRedstoneEmission(true);
        }

        @Override public boolean execute(ModularRouterBlockEntity router) {
            if (!(router.getLevel() instanceof ServerLevel level)) return false;
            var tag = moduleStack.getOrDefault(DataComponents.CUSTOM_DATA, CustomData.EMPTY).copyTag();
            CompoundTag config = tag.getCompound(CONFIG);
            CompoundTag state = tag.getCompound(STATE);
            long now = level.getGameTime();
            if (SettingsStore.blocked(moduleStack, null, now)) return false;
            if (hasAugment(RouterLogistics.TIMING_AUGMENT::get) && now < state.getLong("timing_cooldown_until")) {
                return false;
            }
            boolean moved = kind == Kind.TIMER
                    ? timer(router, level, config, state)
                    : config.getBoolean("pull") ? gatherFluid(router, level, config, state)
                    : distributeFluid(router, level, config, state);
            if (moved) {
                SettingsStore.storeQuarantine(moduleStack, null, Quarantine.CLEAR);
                if (hasAugment(RouterLogistics.TIMING_AUGMENT::get)) {
                    state.putLong("timing_cooldown_until",
                            now + SettingsStore.read(config, "cooldown", 20));
                    save(router, state);
                }
            }
            return moved;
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
            long threshold = config.contains("threshold") ? Math.max(0, config.getLong("threshold")) : 1;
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
            save(router, state);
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

        private boolean distributeFluid(ModularRouterBlockEntity router, ServerLevel level, CompoundTag config, CompoundTag state) {
            var direction = TransferDirection.FROM_ROUTER;
            int limit = FluidPass.allowance(bound(config, "transfer_limit", 250),
                    router.getCurrentFluidTransferAllowance(direction));
            if (limit == 0) return false;
            var rawEscrow = state.getCompound("held_fluid");
            var escrow = FluidStack.parseOptional(level.registryAccess(), rawEscrow);
            if (!rawEscrow.isEmpty() && escrow.isEmpty()) {
                lock(router, state, new IllegalStateException("Unreadable stored fluid"));
                return false;
            }
            var targets = new ArrayList<FluidDistribution.Target>();
            for (var target : orderedTargets()) {
                int weight = Math.max(1, bound(config.getCompound("targets").getCompound(targetKey(target)), "weight", 1));
                targets.add(new FluidDistribution.Target(available(router, level, target)
                        && !SettingsStore.blocked(moduleStack, targetKey(target), level.getGameTime())
                        ? TransferProbe.read("fluid target capability", () -> target.getFluidHandler().orElse(null), null) : null, weight));
            }
            if (escrow.isEmpty()) {
                var source = TransferProbe.read("fluid source capability",
                        () -> router.getBufferCapability(Capabilities.FluidHandler.ITEM), null);
                if (source == null) return false;
                var action = IFluidHandler.FluidAction.SIMULATE;
                var offered = TransferProbe.read("fluid drain simulation", () -> source.drain(limit, action), null);
                if (offered == null || offered.isEmpty() || offered.getAmount() > limit || !allowsFluid(offered)) return false;
                if (targets.stream().noneMatch(t -> t.handler() != null && TransferProbe.read("fluid fill preflight", () -> {
                    int accepted = t.handler().fill(offered.copy(), action);
                    return accepted > 0 && accepted <= offered.getAmount();
                }, false))) return false;
                try {
                    escrow = java.util.Objects.requireNonNull(source.drain(offered.copy(), IFluidHandler.FluidAction.EXECUTE), "Null fluid drain");
                } catch (RuntimeException fault) {
                    lock(router, state, fault);
                    return false;
                }
                if (escrow.isEmpty()) return false;
                state.put("held_fluid", escrow.saveOptional(level.registryAccess()));
                try {
                    router.setBufferItemStack(source.getContainer());
                    if (escrow.getAmount() > offered.getAmount()
                            || !FluidStack.isSameFluidSameComponents(escrow, offered)) {
                        throw new IllegalStateException("Source returned a different fluid or too much");
                    }
                } catch (RuntimeException fault) {
                    lock(router, state, fault);
                    return false;
                }
                save(router, state);
            }
            var strategy = strategy(config);
            if (!allowsFluid(escrow)) return false;
            var result = FluidDistribution.distribute(escrow, targets, limit, state.getInt("cursor"), strategy);
            int charged = result.moved() + result.uncertainOffer();
            if (charged > 0) router.transferredFluid(charged, direction);
            state.put("held_fluid", result.remaining().saveOptional(level.registryAccess()));
            state.putInt("cursor", result.nextTarget());
            if (result.mustLock()) {
                int index = result.uncertainTarget();
                var bound = orderedTargets();
                String faultKey = index >= 0 && index < bound.size() ? targetKey(bound.get(index)) : null;
                SettingsStore.markFault(moduleStack, faultKey, level.getGameTime(), Quarantine.Reason.WRITE_THREW);
                RouterLogistics.LOGGER.warn("Fluid distribution paused at {} after an ambiguous fill", router.getBlockPos());
            }
            save(router, state);
            return result.moved() > 0;
        }

        /** Pulls fluid from bound targets into the buffer container, one target per pass. */
        private boolean gatherFluid(ModularRouterBlockEntity router, ServerLevel level, CompoundTag config, CompoundTag state) {
            var direction = TransferDirection.TO_ROUTER;
            int limit = FluidPass.allowance(bound(config, "transfer_limit", 250),
                    router.getCurrentFluidTransferAllowance(direction));
            if (limit == 0) return false;
            var destination = TransferProbe.read("fluid destination capability",
                    () -> router.getBufferCapability(Capabilities.FluidHandler.ITEM), null);
            if (destination == null) return false;
            var targets = orderedTargets();
            if (targets.isEmpty()) return false;
            int start = Math.floorMod(state.getInt("cursor"), targets.size());
            for (int offset = 0; offset < targets.size(); offset++) {
                int index = (start + offset) % targets.size();
                var target = targets.get(index);
                String key = targetKey(target);
                if (!available(router, level, target) || SettingsStore.blocked(moduleStack, key, level.getGameTime())) continue;
                var source = TransferProbe.read("fluid source capability", () -> target.getFluidHandler().orElse(null), null);
                if (source == null) continue;
                var action = IFluidHandler.FluidAction.SIMULATE;
                var sample = TransferProbe.read("fluid drain simulation", () -> source.drain(limit, action), null);
                if (sample == null || sample.isEmpty() || sample.getAmount() > limit || !allowsFluid(sample)) continue;
                int room = TransferProbe.read("fluid fill simulation", () -> destination.fill(sample, action), 0);
                if (room <= 0) continue;
                var offered = sample.copyWithAmount(Math.min(room, sample.getAmount()));
                FluidStack taken = null;
                try {
                    taken = source.drain(offered, IFluidHandler.FluidAction.EXECUTE);
                } catch (RuntimeException fault) {
                    SettingsStore.markFault(moduleStack, key, level.getGameTime(), Quarantine.Reason.WRITE_THREW);
                    save(router, state);
                    return false;
                }
                if (taken == null || taken.isEmpty() || taken.getAmount() > offered.getAmount()
                        || !FluidStack.isSameFluidSameComponents(taken, offered)) {
                    SettingsStore.markFault(moduleStack, key, level.getGameTime(), Quarantine.Reason.WRITE_THREW);
                    save(router, state);
                    return false;
                }
                int accepted;
                try {
                    accepted = destination.fill(taken, IFluidHandler.FluidAction.EXECUTE);
                } catch (RuntimeException fault) {
                    SettingsStore.markFault(moduleStack, key, level.getGameTime(), Quarantine.Reason.WRITE_THREW);
                    save(router, state);
                    return false;
                }
                boolean refundFailed = false;
                if (accepted < 0 || accepted > taken.getAmount()) {
                    refundFailed = true;
                } else if (accepted < taken.getAmount()) {
                    var rejected = taken.copyWithAmount(taken.getAmount() - accepted);
                    try {
                        int refunded = source.fill(rejected, IFluidHandler.FluidAction.EXECUTE);
                        refundFailed = refunded != rejected.getAmount();
                    } catch (RuntimeException fault) {
                        refundFailed = true;
                    }
                    if (refundFailed) {
                        SettingsStore.markFault(moduleStack, key, level.getGameTime(), Quarantine.Reason.WRITE_THREW);
                    }
                }
                if (accepted > 0) {
                    try {
                        router.setBufferItemStack(destination.getContainer());
                    } catch (RuntimeException fault) {
                        lock(router, state, fault);
                        return false;
                    }
                    router.transferredFluid(accepted, direction);
                    state.putInt("cursor", (index + 1) % targets.size());
                    if (!refundFailed) SettingsStore.storeQuarantine(moduleStack, key, Quarantine.CLEAR);
                    save(router, state);
                    return true;
                }
            }
            save(router, state);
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

        private void lock(ModularRouterBlockEntity router, CompoundTag state, RuntimeException fault) {
            SettingsStore.markFault(moduleStack, null, router.nonNullLevel().getGameTime(), Quarantine.Reason.WRITE_THREW);
            RouterLogistics.LOGGER.warn("Logistics module paused at {} after an ambiguous transfer", router.getBlockPos(), fault);
        }

        private void save(ModularRouterBlockEntity router, CompoundTag state) {
            CustomData.update(DataComponents.CUSTOM_DATA, moduleStack, data -> data.put(STATE, state.copy()));
            router.setChanged();
        }

        private static int bound(CompoundTag config, String key, int fallback) {
            return config.contains(key) ? Math.max(0, Math.min(1_000_000, config.getInt(key))) : fallback;
        }
    }
}
