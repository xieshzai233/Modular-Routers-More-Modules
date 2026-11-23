package io.github.xieshzai233.routerlogistics.integration;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.function.Supplier;

import io.github.xieshzai233.routerlogistics.RouterLogistics;
import io.github.xieshzai233.routerlogistics.logic.Allocation;
import io.github.xieshzai233.routerlogistics.logic.ControlSequence;
import io.github.xieshzai233.routerlogistics.logic.InventoryCondition;
import io.github.xieshzai233.routerlogistics.logic.FluidPass;
import io.github.xieshzai233.routerlogistics.logic.Quarantine;
import io.github.xieshzai233.routerlogistics.logic.TransferProbe;
import me.desht.modularrouters.logic.settings.TransferDirection;
import me.desht.modularrouters.block.tile.ModularRouterBlockEntity;
import me.desht.modularrouters.client.util.TintColor;
import me.desht.modularrouters.core.ModItems;
import me.desht.modularrouters.item.module.SenderModule2;
import me.desht.modularrouters.logic.ModuleTarget;
import me.desht.modularrouters.logic.compiled.CompiledModule;
import net.minecraft.core.component.DataComponents;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.CustomData;
import net.minecraft.world.item.context.UseOnContext;
import net.neoforged.neoforge.capabilities.Capabilities;

/** Reuses the base module item, filter, binding, termination and server execution. */
public final class LogisticsModule extends SenderModule2 {
    public enum Kind { CONDITION, TIMER, ENERGY, FLUID }
    static final String CONFIG = "routerlogistics_config";
    static final String STATE = "routerlogistics_state";
    public Kind kind() { return kind; }
    private final Kind kind;

    public LogisticsModule(Kind kind) {
        super(ModItems.moduleProps(), (router, stack) -> new Logic(router, stack, kind));
        this.kind = kind;
    }

    @Override public TintColor getItemTint() { return TintColor.WHITE; }
    @Override public net.minecraft.world.inventory.MenuType<? extends me.desht.modularrouters.container.ModuleMenu> getMenuType() {
        return io.github.xieshzai233.routerlogistics.RouterLogistics.LOGISTICS_MENU.get();
    }
    @Override public int getEnergyCost(ItemStack stack) {
        var costs = me.desht.modularrouters.config.ConfigHolder.common.energyCosts;
        return switch (kind) {
            case ENERGY -> costs.energydistributorModuleEnergyCost.get();
            case FLUID -> costs.fluidModule2EnergyCost.get();
            default -> costs.detectorModuleEnergyCost.get();
        };
    }
    @Override public int getMaxTargets() { return kind == Kind.CONDITION || kind == Kind.TIMER ? 1 : 8; }

    @Override public boolean isValidTarget(UseOnContext context) {
        var level = context.getLevel();
        var pos = context.getClickedPos();
        var face = context.getClickedFace();
        if (!level.isLoaded(pos)) return false;
        return TransferProbe.read("logistics target binding", () -> switch (kind) {
            case CONDITION, TIMER -> level.getCapability(Capabilities.ItemHandler.BLOCK, pos, face) != null
                    || level.getCapability(Capabilities.FluidHandler.BLOCK, pos, face) != null;
            case ENERGY -> level.getCapability(Capabilities.EnergyStorage.BLOCK, pos, face) != null;
            case FLUID -> level.getCapability(Capabilities.FluidHandler.BLOCK, pos, face) != null;
        }, false);
    }

    static List<ModuleTarget> orderedTargets(java.util.Collection<ModuleTarget> targets) {
        return targets.stream().sorted(Comparator.comparingLong((ModuleTarget target) -> target.gPos.pos().asLong())
                .thenComparingInt(target -> target.face == null ? -1 : target.face.ordinal())).toList();
    }

    public static String targetKey(ModuleTarget target) {
        return target.gPos.dimension().location() + "/" + target.gPos.pos().asLong()
                + "/" + (target.face == null ? "none" : target.face.getName());
    }

    /** Drops latches for targets that are no longer bound, so the module NBT cannot grow forever. */
    static boolean pruneThresholds(CompoundTag state, java.util.Collection<ModuleTarget> targets) {
        var live = new java.util.HashSet<String>();
        for (ModuleTarget target : targets) live.add("threshold_" + targetKey(target));
        boolean changed = false;
        for (String key : java.util.Set.copyOf(state.getAllKeys())) {
            if (key.startsWith("threshold_") && !live.contains(key)) {
                state.remove(key);
                changed = true;
            }
        }
        return changed;
    }

    private static final class Logic extends CompiledModule {
        private static final int TIMING_COOLDOWN_TICKS = 20;
        private final ItemStack moduleStack;
        private final Kind kind;
        private long lastTick = -1;

        Logic(ModularRouterBlockEntity router, ItemStack stack, Kind kind) {
            super(router, stack);
            this.moduleStack = stack;
            this.kind = kind;
        }

        @Override public void onCompiled(ModularRouterBlockEntity router) {
            super.onCompiled(router);
            if (kind == Kind.TIMER) router.setAllowRedstoneEmission(true);
        }

        @Override public boolean execute(ModularRouterBlockEntity router) {
            if (!(router.getLevel() instanceof ServerLevel level)) return false;
            var tag = moduleStack.getOrDefault(DataComponents.CUSTOM_DATA, CustomData.EMPTY).copyTag();
            CompoundTag config = tag.getCompound(CONFIG);
            CompoundTag state = tag.getCompound(STATE);
            long now = level.getGameTime();
            if (SettingsStore.blocked(moduleStack, null, now)) return false;
            // Augments only apply to the fluid distribution host; older saves may still carry them elsewhere.
            if (kind == Kind.FLUID && !timingGate(level, state)) return false;
            boolean moved = switch (kind) {
                case CONDITION -> evaluateCondition(level, getTarget(), config) == InventoryCondition.Outcome.MATCH;
                case TIMER -> timer(router, level, config, state);
                case ENERGY -> distributeEnergy(router, level, config, state);
                case FLUID -> distributeFluid(router, level, config, state);
            };
            if (moved) SettingsStore.storeQuarantine(moduleStack, null, Quarantine.CLEAR);
            if (moved && kind == Kind.FLUID && hasAugment(RouterLogistics.TIMING_AUGMENT::get)) {
                state.putLong("timing_cooldown_until", level.getGameTime() + TIMING_COOLDOWN_TICKS);
                save(router, state);
            }
            return moved;
        }

        private boolean hasAugment(Supplier<net.minecraft.world.item.Item> augment) {
            return getAugmentCount(augment) > 0;
        }

        private boolean timingGate(ServerLevel level, CompoundTag state) {
            if (!hasAugment(RouterLogistics.TIMING_AUGMENT::get)) return true;
            return level.getGameTime() >= state.getLong("timing_cooldown_until");
        }

        /** Distribution gate: one independent reading and hysteresis latch per bound target. */
        private boolean targetCondition(ServerLevel level, ModuleTarget target, CompoundTag config,
                                        CompoundTag state, boolean fluidOnly) {
            if (!hasAugment(RouterLogistics.REMOTE_CONDITION_AUGMENT::get)) return true;
            boolean fluids = fluidOnly || config.getBoolean("measure_fluid");
            var observation = fluids
                    ? RemoteInventory.fluids(level, target, stack -> getFilter().isEmpty() || getFilter().testFluid(stack.getFluid()))
                    : RemoteInventory.items(level, target, stack -> getFilter().isEmpty() || getFilter().test(stack));
            if (observation.isEmpty()) return false;
            if (!hasAugment(RouterLogistics.DUAL_THRESHOLD_AUGMENT::get)) {
                var comparison = config.getBoolean("below") ? InventoryCondition.Comparison.BELOW : InventoryCondition.Comparison.AT_LEAST;
                long threshold = config.contains("threshold") ? Math.max(0, config.getLong("threshold")) : 1;
                return new InventoryCondition(comparison, threshold).evaluate(observation) == InventoryCondition.Outcome.MATCH;
            }
            long low = Math.max(0, config.getLong("low_threshold"));
            long high = Math.max(0, config.getLong("high_threshold"));
            if (high <= low) return false;
            String key = "threshold_" + targetKey(target);
            long amount = observation.getAsLong();
            boolean enabled = state.getBoolean(key);
            boolean next = enabled;
            if (amount < low) next = true;
            else if (amount >= high) next = false;
            if (next != enabled) state.putBoolean(key, next);
            return next;
        }

        private InventoryCondition.Outcome evaluateCondition(ServerLevel level, ModuleTarget target, CompoundTag config) {
            if (target == null) return InventoryCondition.Outcome.UNAVAILABLE;
            var observation = config.getBoolean("measure_fluid")
                    ? RemoteInventory.fluids(level, target, stack -> getFilter().isEmpty() || getFilter().testFluid(stack.getFluid()))
                    : RemoteInventory.items(level, target, stack -> getFilter().isEmpty() || getFilter().test(stack));
            var comparison = config.getBoolean("below") ? InventoryCondition.Comparison.BELOW : InventoryCondition.Comparison.AT_LEAST;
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
            return ready && tick.readyBranch() == ControlSequence.Branch.ON_MATCH;
        }

        private List<ModuleTarget> orderedTargets() {
            return LogisticsModule.orderedTargets(getTargets());
        }

        private boolean available(ModularRouterBlockEntity router, ServerLevel level, ModuleTarget target) {
            return target.isSameWorld(level) && !target.gPos.pos().equals(router.getBlockPos()) && level.isLoaded(target.gPos.pos());
        }

        private boolean distributeEnergy(ModularRouterBlockEntity router, ServerLevel level, CompoundTag config, CompoundTag state) {
            var source = router.getEnergyStorage();
            if (source == null) return false;
            int held = Math.max(0, state.getInt("held_energy"));
            if (held > 0) {
                int returned;
                try {
                    returned = source.receiveEnergy(held, false);
                    if (returned < 0 || returned > held) throw new IllegalStateException("Invalid retained FE refund amount");
                } catch (RuntimeException fault) {
                    lock(router, state, fault);
                    save(router, state);
                    return false;
                }
                state.putInt("held_energy", held - returned);
                save(router, state);
                return returned > 0;
            }
            var sinks = new ArrayList<EnergyDispatch.Target>();
            int budget = Math.max(0, router.getEnergyXferRate());
            for (var target : orderedTargets()) {
                var settings = config.getCompound("targets").getCompound(targetKey(target));
                int quota = bound(settings, "quota", budget);
                sinks.add(new EnergyDispatch.Target(available(router, level, target) ? TransferProbe.read("energy target capability", () -> target.getEnergyHandler().orElse(null), null) : null,
                        settings.getInt("priority"), quota, Math.min(quota, bound(settings, "minimum", 0)),
                        settings.contains("demand") ? Math.max(0, settings.getInt("demand")) : Integer.MAX_VALUE));
            }
            var result = EnergyDispatch.send(source, sinks, budget, state.getInt("cursor"));
            state.putInt("cursor", result.nextTarget());
            state.putInt("held_energy", result.retained());
            if (result.uncertainTarget() >= 0) {
                SettingsStore.markFault(moduleStack, null, level.getGameTime(), Quarantine.Reason.WRITE_THREW);
                RouterLogistics.LOGGER.error("Energy dispatch stopped at {} after an ambiguous transfer", router.getBlockPos(), result.fault());
            }
            save(router, state);
            return result.delivered() > 0;
        }

        private boolean distributeFluid(ModularRouterBlockEntity router, ServerLevel level, CompoundTag config, CompoundTag state) {
            var direction = TransferDirection.FROM_ROUTER;
            int limit = FluidPass.allowance(bound(config, "transfer_limit", 250),
                    router.getCurrentFluidTransferAllowance(direction));
            if (limit == 0) return false;
            var rawEscrow = state.getCompound("held_fluid");
            var escrow = net.neoforged.neoforge.fluids.FluidStack.parseOptional(level.registryAccess(), rawEscrow);
            if (!rawEscrow.isEmpty() && escrow.isEmpty()) {
                lock(router, state, new IllegalStateException("Unreadable stored fluid"));
                save(router, state);
                return false;
            }
            var targets = new ArrayList<FluidDistribution.Target>();
            var bound = orderedTargets();
            boolean conditionsChanged = pruneThresholds(state, bound);
            for (var target : bound) {
                int weight = Math.max(1, bound(config.getCompound("targets").getCompound(targetKey(target)), "weight", 1));
                String key = "threshold_" + targetKey(target);
                boolean before = state.getBoolean(key);
                boolean allowed = available(router, level, target)
                        && !SettingsStore.blocked(moduleStack, targetKey(target), level.getGameTime())
                        && targetCondition(level, target, config, state, true);
                conditionsChanged |= state.getBoolean(key) != before;
                targets.add(new FluidDistribution.Target(allowed
                        ? TransferProbe.read("fluid target capability", () -> target.getFluidHandler().orElse(null), null) : null, weight));
            }
            if (conditionsChanged) save(router, state);
            if (escrow.isEmpty()) {
                var source = TransferProbe.read("fluid source capability",
                        () -> router.getBufferCapability(Capabilities.FluidHandler.ITEM), null);
                if (source == null) return false;
                var action = net.neoforged.neoforge.fluids.capability.IFluidHandler.FluidAction.SIMULATE;
                var offered = TransferProbe.read("fluid drain simulation", () -> source.drain(limit, action), null);
                if (offered == null || offered.isEmpty() || offered.getAmount() > limit || !allowsFluid(offered)) return false;
                if (targets.stream().noneMatch(t -> t.handler() != null && TransferProbe.read("fluid fill preflight", () -> {
                    int accepted = t.handler().fill(offered.copy(), action);
                    return accepted > 0 && accepted <= offered.getAmount();
                }, false))) return false;
                try {
                    escrow = java.util.Objects.requireNonNull(source.drain(offered.copy(),
                            net.neoforged.neoforge.fluids.capability.IFluidHandler.FluidAction.EXECUTE), "Null fluid drain");
                } catch (RuntimeException fault) {
                    lock(router, state, fault);
                    save(router, state);
                    return false;
                }
                if (escrow.isEmpty()) return false;
                state.put("held_fluid", escrow.saveOptional(level.registryAccess()));
                try {
                    router.setBufferItemStack(source.getContainer());
                    if (escrow.getAmount() > offered.getAmount()
                            || !net.neoforged.neoforge.fluids.FluidStack.isSameFluidSameComponents(escrow, offered)) {
                        throw new IllegalStateException("Source returned a different fluid or too much");
                    }
                } catch (RuntimeException fault) {
                    lock(router, state, fault);
                    save(router, state);
                    return false;
                }
                save(router, state);
            }
            var strategy = switch (config.getInt("strategy")) {
                case 1 -> Allocation.FluidStrategy.WEIGHTED;
                case 2 -> Allocation.FluidStrategy.AVAILABLE_CAPACITY;
                default -> Allocation.FluidStrategy.ROUND_ROBIN;
            };
            // The stored remainder can outlive the filter configuration that admitted it.
            if (!allowsFluid(escrow)) return false;
            var result = FluidDistribution.distribute(escrow, targets, limit, state.getInt("cursor"), strategy);
            // An ambiguous fill may have accepted its full offer; reserve that allowance as well.
            int charged = result.moved() + result.uncertainOffer();
            if (charged > 0) router.transferredFluid(charged, direction);
            state.put("held_fluid", result.remaining().saveOptional(level.registryAccess()));
            state.putInt("cursor", result.nextTarget());
            if (result.mustLock()) {
                int index = result.uncertainTarget();
                String faultKey = index >= 0 && index < bound.size() ? targetKey(bound.get(index)) : null;
                SettingsStore.markFault(moduleStack, faultKey, level.getGameTime(), Quarantine.Reason.WRITE_THREW);
                RouterLogistics.LOGGER.error("Fluid distribution stopped at {} after an ambiguous transfer", router.getBlockPos(), result.fault());
            }
            save(router, state);
            return result.moved() > 0;
        }

        private boolean allowsFluid(net.neoforged.neoforge.fluids.FluidStack stack) {
            return TransferProbe.read("fluid module filter", () -> getFilter().testFluid(stack.getFluid()), false);
        }

        private void lock(ModularRouterBlockEntity router, CompoundTag state, RuntimeException fault) {
            SettingsStore.markFault(moduleStack, null, router.nonNullLevel().getGameTime(), Quarantine.Reason.WRITE_THREW);
            RouterLogistics.LOGGER.error("Logistics module paused at {} after an ambiguous transfer", router.getBlockPos(), fault);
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
