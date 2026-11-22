package io.github.xieshzai233.routerlogistics.logic;

import java.util.List;
import java.util.Map;
import java.util.WeakHashMap;

import com.yuuhamu.routerupgradecore.api.ModuleKind;
import com.yuuhamu.routerupgradecore.api.RouterModeProvider;
import com.yuuhamu.routerupgradecore.api.ModuleTargeting;
import io.github.xieshzai233.routerlogistics.RouterLogistics;
import me.desht.modularrouters.block.tile.ModularRouterBlockEntity;
import me.desht.modularrouters.logic.ModuleTarget;
import me.desht.modularrouters.logic.compiled.CompiledDistributorModule;
import me.desht.modularrouters.logic.compiled.CompiledModule;
import mekanism.api.Action;
import mekanism.api.chemical.ChemicalStack;
import mekanism.api.chemical.IChemicalHandler;
import net.minecraft.core.Direction;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.level.block.Block;
import net.neoforged.neoforge.capabilities.BlockCapability;
import net.neoforged.neoforge.common.util.INBTSerializable;

public final class ChemicalMode implements RouterModeProvider {
    public static final BlockCapability<IChemicalHandler, Direction> CHEMICAL = BlockCapability.createSided(
            ResourceLocation.fromNamespaceAndPath("mekanism", "chemical_handler"), IChemicalHandler.class);
    private static final long CAPACITY = 16_000;
    private static final long PER_ITEM_RATE = 250;
    private static final String SNAPSHOT_KEY = "routerlogistics_chemical_snapshot";
    private final Map<CompiledModule, Integer> cursors = new WeakHashMap<>();

    public static final class Persistent implements INBTSerializable<CompoundTag> {
        ChemicalBuffer buffer = new ChemicalBuffer();
        private ChemicalFilter ports = new ChemicalFilter();
        private final Map<ModuleKind, ChemicalFilter> rules = new java.util.EnumMap<>(ModuleKind.class);

        boolean accepts(ChemicalStack stack, ModuleKind kind) {
            var id = mekanism.api.MekanismAPI.CHEMICAL_REGISTRY.getKey(stack.getChemical());
            return ports.accepts(id) && (kind == null || !rules.containsKey(kind) || rules.get(kind).accepts(id));
        }

        @Override public CompoundTag serializeNBT(HolderLookup.Provider registries) {
            var tag = buffer.save(registries);
            tag.put("port_filter", ports.save());
            var modules = new CompoundTag();
            rules.forEach((kind, filter) -> modules.put(kind.name(), filter.save()));
            tag.put("mode_filters", modules);
            return tag;
        }
        @Override public void deserializeNBT(HolderLookup.Provider registries, CompoundTag tag) {
            buffer = ChemicalBuffer.load(registries, tag);
            if (tag.contains("port_filter")) {
                ports = ChemicalFilter.load(tag.getCompound("port_filter"));
            } else {
                var legacy = new CompoundTag();
                if (tag.contains("blacklist")) legacy.putBoolean("blacklist", tag.getBoolean("blacklist"));
                legacy.put("ids", tag.getList("filter", net.minecraft.nbt.Tag.TAG_STRING).copy());
                ports = ChemicalFilter.load(legacy);
            }
            rules.clear();
            var modules = tag.getCompound("mode_filters");
            for (var kind : ModuleKind.values()) {
                if (modules.contains(kind.name())) rules.put(kind, ChemicalFilter.load(modules.getCompound(kind.name())));
            }
        }
    }

    public static boolean configureFilter(ModularRouterBlockEntity router, ModuleKind kind, boolean blacklist,
                                          ResourceLocation id, boolean add) {
        if (!(router.getLevel() instanceof ServerLevel)
                || !(com.yuuhamu.routerupgradecore.api.RouterUpgradeCore.getActiveProvider(router) instanceof ChemicalMode)) return false;
        var settings = router.getData(RouterLogistics.CHEMICAL_BUFFER.get());
        var filter = kind == null ? settings.ports : settings.rules.computeIfAbsent(kind, ignored -> new ChemicalFilter());
        if (!filter.configure(blacklist, id, add)) return false;
        changed(router);
        return true;
    }

    public static boolean hasProtectedContents(ModularRouterBlockEntity router) {
        if (!(router.getLevel() instanceof ServerLevel)) return false;
        var type = RouterLogistics.CHEMICAL_BUFFER.get();
        return router.hasData(type) && !router.getData(type).buffer.canDetach();
    }

    private static ChemicalBuffer buffer(ModularRouterBlockEntity router) {
        return router.getData(RouterLogistics.CHEMICAL_BUFFER.get()).buffer;
    }

    private static void changed(ModularRouterBlockEntity router) {
        router.setChanged();
        var state = router.getBlockState();
        router.nonNullLevel().sendBlockUpdated(router.getBlockPos(), state, state, Block.UPDATE_CLIENTS);
    }

    private static IChemicalHandler resolve(ModularRouterBlockEntity router, ModuleTarget target) {
        if (!(router.getLevel() instanceof ServerLevel origin) || target == null) return null;
        ServerLevel world = origin.getServer().getLevel(target.gPos.dimension());
        if (world == null || world == origin && target.gPos.pos().equals(router.getBlockPos())
                || !world.isLoaded(target.gPos.pos())) return null;
        return TransferProbe.read("bound chemical capability", () -> target.getCapability(CHEMICAL).orElse(null), null);
    }

    private static IChemicalHandler sender(ModularRouterBlockEntity router, CompiledModule module) {
        if (!usesLineScan(module.getClass())) {
            return resolve(router, ModuleTargeting.getTarget(module));
        }
        return TransferProbe.read("Sender Mk1 chemical scan", () -> scanAdjacentLine(router, module), null);
    }

    private static IChemicalHandler scanAdjacentLine(ModularRouterBlockEntity router, CompiledModule module) {
        var target = ModuleTargeting.getTarget(module);
        var direction = module.getAbsoluteFacing();
        if (!(router.getLevel() instanceof ServerLevel world) || target == null || direction == null) return null;
        var pos = target.gPos.pos().mutable();
        for (int step = 0; step < module.getRange(); step++, pos.move(direction)) {
            if (!world.isLoaded(pos)) return null;
            var capability = world.getCapability(CHEMICAL, pos, target.face);
            if (capability != null) return capability;
            var block = world.getBlockState(pos);
            if (me.desht.modularrouters.util.MiscUtil.blockHasSolidSide(block, world, pos, direction)
                    && block.isSolidRender(world, pos)) return null;
        }
        return null;
    }

    static boolean usesLineScan(Class<?> compiledType) {
        return compiledType == me.desht.modularrouters.logic.compiled.CompiledSenderModule1.class;
    }

    @Override public boolean relaxTargetValidation(Item item, UseOnContext context) {
        return context.getLevel().isLoaded(context.getClickedPos()) && TransferProbe.read("chemical target binding",
                () -> context.getLevel().getCapability(CHEMICAL, context.getClickedPos(), context.getClickedFace()) != null,
                false);
    }

    @Override public boolean executeModuleLogic(ModularRouterBlockEntity router, ModuleKind kind, CompiledModule module) {
        if (!(router.getLevel() instanceof ServerLevel world)) return false;
        var itemFilter = ModuleChemicalFilter.compile(module);
        var settings = router.getData(RouterLogistics.CHEMICAL_BUFFER.get());
        java.util.function.Predicate<ChemicalStack> accepts = stack -> settings.accepts(stack, kind) && itemFilter.test(stack);
        long budget = PER_ITEM_RATE * module.getItemsPerTick(router);
        var result = buffer(router).apply(contents -> switch (kind) {
            case PULLER -> ChemicalTransfer.pull(contents, CAPACITY, resolve(router, ModuleTargeting.getTarget(module)), budget, accepts);
            case SENDER -> ChemicalTransfer.push(contents, sender(router, module), budget, accepts);
            case VOID -> ChemicalTransfer.voidMatching(contents,
                    Math.min(budget, contents.getAmount() - module.getRegulationAmount()), accepts);
            case DISTRIBUTOR -> {
                if (!(module instanceof CompiledDistributorModule distributor)) {
                    yield new ChemicalTransfer.Result(contents, 0, null);
                }
                var targets = ModuleTargeting.getTargets(module).stream().map(target -> resolve(router, target)).toList();
                var distribution = ChemicalTransfer.distribute(contents, targets, cursors.getOrDefault(module, 0),
                        CAPACITY, budget, accepts,
                        distributor.isPulling() ? ChemicalTransfer.Direction.INTO_ROUTER : ChemicalTransfer.Direction.OUT_OF_ROUTER,
                        ChemicalTransfer.Strategy.valueOf(distributor.getDistributionStrategy().name()), world.getRandom()::nextInt);
                cursors.put(module, distribution.nextTarget());
                yield distribution.transfer();
            }
        }, () -> changed(router));
        if (result.fault() != null) {
            RouterLogistics.LOGGER.error("Chemical buffer locked at {}: {}", router.getBlockPos(),
                    result.fault().message(), result.fault().cause());
        }
        return result.transferred() > 0;
    }

    @Override @SuppressWarnings("unchecked")
    public <T> T getCapability(ModularRouterBlockEntity router, BlockCapability<T, Direction> capability, Direction side) {
        if (capability != CHEMICAL) return null;
        return (T) new Port(router);
    }

    private record Port(ModularRouterBlockEntity router) implements IChemicalHandler {
        private boolean canOperate() {
            return router.getLevel() instanceof ServerLevel && !router.isRemoved()
                    && com.yuuhamu.routerupgradecore.api.RouterUpgradeCore.getActiveProvider(router) instanceof ChemicalMode;
        }
        @Override public int getChemicalTanks() { return 1; }
        @Override public ChemicalStack getChemicalInTank(int tank) {
            return tank == 0 && canOperate() && !buffer(router).isLocked() ? buffer(router).contents() : ChemicalStack.EMPTY;
        }
        @Override public void setChemicalInTank(int tank, ChemicalStack stack) {
            throw new UnsupportedOperationException("Router chemical port requires insert/extract");
        }
        @Override public long getChemicalTankCapacity(int tank) { return tank == 0 && canOperate() ? CAPACITY : 0; }
        @Override public boolean isValid(int tank, ChemicalStack stack) {
            return tank == 0 && canOperate() && !stack.isEmpty() && !stack.isRadioactive()
                    && router.getData(RouterLogistics.CHEMICAL_BUFFER.get()).accepts(stack, null);
        }
        @Override public ChemicalStack insertChemical(int tank, ChemicalStack stack, Action action) {
            if (!isValid(tank, stack) || buffer(router).isLocked()) return stack;
            ChemicalStack before = buffer(router).contents();
            if (!before.isEmpty() && !ChemicalStack.isSameChemical(stack, before)) return stack;
            long accepted = Math.max(0, Math.min(stack.getAmount(), CAPACITY - before.getAmount()));
            if (accepted == 0) return stack;
            if (action == Action.EXECUTE) {
                buffer(router).apply(previous -> new ChemicalTransfer.Result(
                        stack.copyWithAmount(previous.getAmount() + accepted), accepted, null), () -> changed(router));
            }
            return stack.copyWithAmount(stack.getAmount() - accepted);
        }
        @Override public ChemicalStack extractChemical(int tank, long amount, Action action) {
            ChemicalStack before = getChemicalInTank(tank);
            long extracted = Math.min(before.getAmount(), amount);
            if (extracted <= 0 || before.isRadioactive()) return ChemicalStack.EMPTY;
            if (action == Action.EXECUTE) {
                buffer(router).apply(previous -> new ChemicalTransfer.Result(
                        previous.copyWithAmount(previous.getAmount() - extracted), extracted, null), () -> changed(router));
            }
            return before.copyWithAmount(extracted);
        }
    }

    @Override public void load(ModularRouterBlockEntity router, CompoundTag tag, HolderLookup.Provider registries) {}
    @Override public void saveAdditional(ModularRouterBlockEntity router, CompoundTag tag, HolderLookup.Provider registries) {
        // The attachment persists independently of whether the mode upgrade is installed.
    }
    @Override public void getUpdateTag(ModularRouterBlockEntity router, CompoundTag tag, HolderLookup.Provider registries) {
        ChemicalStack stack = buffer(router).contents();
        if (!stack.isEmpty()) tag.put(SNAPSHOT_KEY, stack.save(registries));
    }
    @Override public void handleUpdateTag(ModularRouterBlockEntity router, CompoundTag tag, HolderLookup.Provider registries) {
        var snapshot = new CompoundTag();
        var raw = tag.get(SNAPSHOT_KEY);
        if (raw != null) snapshot.put("contents", raw.copy());
        router.getData(RouterLogistics.CHEMICAL_BUFFER.get()).buffer = ChemicalBuffer.load(registries, snapshot);
    }
    @Override public List<Component> getBufferTooltip(ModularRouterBlockEntity router) {
        ChemicalStack stack = buffer(router).contents();
        return stack.isEmpty() ? List.of() : List.of(stack.getTextComponent(),
                Component.translatable("gui.routerlogistics.chemical_amount", stack.getAmount(), CAPACITY));
    }
    @Override public void onRemoved(ModularRouterBlockEntity router) {}
    @Override public void onCompileUpgrades(ModularRouterBlockEntity router) {
        router.nonNullLevel().invalidateCapabilities(router.getBlockPos());
    }
}
