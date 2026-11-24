package io.github.xieshzai233.routerlogistics.integration;

import java.util.ArrayList;
import java.util.function.IntUnaryOperator;
import java.util.function.Predicate;
import java.util.function.Supplier;

import io.github.xieshzai233.routerlogistics.logic.TransferProbe;
import me.desht.modularrouters.block.tile.ModularRouterBlockEntity;
import me.desht.modularrouters.logic.ModuleTarget;
import me.desht.modularrouters.logic.settings.TransferDirection;
import me.desht.modularrouters.util.fake_player.RouterFakePlayer;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.tags.FluidTags;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.BucketPickup;
import net.minecraft.world.level.block.LiquidBlockContainer;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.material.FlowingFluid;
import net.minecraft.world.level.material.Fluid;
import net.minecraft.world.level.material.Fluids;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.common.CommonHooks;
import net.neoforged.neoforge.common.util.BlockSnapshot;
import net.neoforged.neoforge.event.EventHooks;
import net.neoforged.neoforge.fluids.FluidStack;
import net.neoforged.neoforge.fluids.FluidType;
import net.neoforged.neoforge.fluids.FluidUtil;
import net.neoforged.neoforge.fluids.capability.IFluidHandler;

/** One bucket at a time, acting on the loaded target level, never on the router's local coordinates. */
final class WorldFluidTransfer {
    private static final int BUCKET = FluidType.BUCKET_VOLUME;
    private WorldFluidTransfer() {}

    record Plan(FluidStack request, IFluidHandler worldPort) {}
    private record Placement(BlockPos pos, BlockState expected, boolean waterlog) {}

    static int move(ModularRouterBlockEntity router, ServerLevel remote, ModuleTarget target, CompoundTag state,
                    ItemStack module, IFluidHandler buffer, TransferDirection direction, boolean force,
                    int limit, Predicate<FluidStack> filter) {
        if (!wholeBucketFits(limit) || target.face == null) return 0;
        boolean pull = direction == TransferDirection.TO_ROUTER;
        var plan = TransferProbe.read(TransferProbe.Op.WORLD_FLUID_PREFLIGHT, () -> pull
                ? planPickup(router, remote, target, buffer, filter)
                : planPlace(router, remote, target, buffer, filter, force), null);
        if (plan == null) return 0;
        return FluidTransfer.execute(router, state, LogisticsModule.targetKey(target), null, direction,
                pull ? plan.worldPort() : buffer, pull ? buffer : plan.worldPort(), plan.request(), true, module);
    }

    static boolean wholeBucketFits(int limit) { return limit >= BUCKET; }

    private static Plan planPickup(ModularRouterBlockEntity router, ServerLevel level, ModuleTarget target,
                                   IFluidHandler buffer, Predicate<FluidStack> filter) {
        var pos = target.gPos.pos();
        if (!loaded(level, pos)) return null;
        BlockState expected = level.getBlockState(pos);
        var contents = expected.getFluidState();
        if (!(expected.getBlock() instanceof BucketPickup pickup) || !contents.isSource() || contents.isEmpty()) return null;
        var request = new FluidStack(contents.getType(), BUCKET);
        if (!filter.test(request) || buffer.fill(request.copy(), IFluidHandler.FluidAction.SIMULATE) != BUCKET) return null;
        var actor = actor(router, level, pos);
        if (!interact(level, pos, target.face, actor, new ItemStack(Items.BUCKET))) return null;
        return new Plan(request, port(() -> {
            if (!loaded(level, pos) || level.getBlockState(pos) != expected) return FluidStack.EMPTY;
            var breakEvent = new net.neoforged.neoforge.event.level.BlockEvent.BreakEvent(level, pos, expected, actor);
            if (net.neoforged.neoforge.common.NeoForge.EVENT_BUS.post(breakEvent).isCanceled()
                    || !loaded(level, pos) || level.getBlockState(pos) != expected) return FluidStack.EMPTY;
            var picked = pickup.pickupBlock(actor, level, pos, expected);
            if (!loaded(level, pos)) throw new IllegalStateException("Pickup target became unavailable");
            var after = level.getFluidState(pos);
            if (picked.isEmpty() && level.getBlockState(pos) == expected) return FluidStack.EMPTY;
            var actual = FluidUtil.getFluidContained(picked).orElse(FluidStack.EMPTY);
            if (actual.getAmount() != BUCKET || !FluidStack.isSameFluidSameComponents(request, actual)
                    || after.isSource() && after.getType() == request.getFluid()) {
                throw new IllegalStateException("World pickup did not confirm one matching bucket");
            }
            level.gameEvent(actor, net.minecraft.world.level.gameevent.GameEvent.FLUID_PICKUP, pos);
            return actual;
        }, null));
    }

    private static Plan planPlace(ModularRouterBlockEntity router, ServerLevel level, ModuleTarget target,
                                  IFluidHandler buffer, Predicate<FluidStack> filter, boolean force) {
        var pos = target.gPos.pos();
        if (!loaded(level, pos)) return null;
        var actor = actor(router, level, pos);
        var request = FluidTransfer.sample(buffer, BUCKET, filter, offered -> {
            if (offered.getAmount() != BUCKET || !FluidStack.isSameFluidSameComponents(offered,
                    new FluidStack(offered.getFluid(), BUCKET))) return 0;
            return placement(router, level, target, actor, offered.getFluid(), force) == null ? 0 : BUCKET;
        });
        if (request.isEmpty()) return null;
        var fluid = request.getFluid();
        var place = placement(router, level, target, actor, fluid, force);
        if (place == null || fluid.getBucket() == Items.AIR
                || !interact(level, pos, target.face, actor, new ItemStack(fluid.getBucket()))) return null;
        return new Plan(request, port(null, amount -> {
            if (amount != BUCKET) return 0;
            var live = placement(router, level, target, actor, fluid, force);
            if (!place.equals(live) || !canEdit(level, place.pos(), target.face, actor, new ItemStack(fluid.getBucket()))) return 0;
            return place(level, target.face, actor, place, request) ? BUCKET : 0;
        }));
    }

    private static Placement placement(ModularRouterBlockEntity router, ServerLevel level, ModuleTarget target,
                                       RouterFakePlayer actor, Fluid fluid, boolean force) {
        if (!(fluid instanceof FlowingFluid flowing) || flowing.getSource(false).createLegacyBlock().isAir()) return null;
        var bound = target.gPos.pos();
        if (!loaded(level, bound)) return null;
        var here = placementAt(router, level, bound, actor, fluid, force);
        return here != null ? here : placementAt(router, level, bound.relative(target.face), actor, fluid, force);
    }

    private static Placement placementAt(ModularRouterBlockEntity router, ServerLevel level, BlockPos pos,
                                         RouterFakePlayer actor, Fluid fluid, boolean force) {
        if (!loaded(level, pos) || level == router.getLevel() && pos.equals(router.getBlockPos())) return null;
        var expected = level.getBlockState(pos);
        if (expected.getBlock() instanceof LiquidBlockContainer container
                && container.canPlaceLiquid(actor, level, pos, expected, fluid)) return new Placement(pos, expected, true);
        if (expected.isAir() || force && !expected.hasBlockEntity() && !expected.isSolid()
                && expected.canBeReplaced(fluid) && !expected.getFluidState().isSource()) {
            return new Placement(pos, expected, false);
        }
        return null;
    }

    private static boolean place(ServerLevel level, Direction face, RouterFakePlayer actor, Placement place, FluidStack stack) {
        var pos = place.pos();
        if (!loaded(level, pos) || !level.isLoaded(pos.relative(face.getOpposite())) || level.getBlockState(pos) != place.expected()
                || level.captureBlockSnapshots || level.restoringBlockSnapshots || !level.capturedBlockSnapshots.isEmpty()) return false;
        var fluid = (FlowingFluid) stack.getFluid();
        if (fluid.getFluidType().isVaporizedOnPlacement(level, pos, stack) || level.dimensionType().ultraWarm() && fluid.is(FluidTags.WATER)) {
            fluid.getFluidType().onVaporize(actor, level, pos, stack);
            return true;
        }
        var source = fluid.getSource(false);
        boolean written;
        var snapshots = new ArrayList<BlockSnapshot>();
        level.captureBlockSnapshots = true;
        try {
            written = place.waterlog()
                    ? ((LiquidBlockContainer) place.expected().getBlock()).placeLiquid(level, pos, place.expected(), source)
                    : level.setBlock(pos, source.createLegacyBlock(), Block.UPDATE_ALL);
        } finally {
            level.captureBlockSnapshots = false;
            snapshots.addAll(level.capturedBlockSnapshots);
            level.capturedBlockSnapshots.clear();
        }
        var placed = level.getFluidState(pos);
        boolean confirmed = written && placed.isSource() && placed.getType() == source.getType() && !snapshots.isEmpty();
        if (!confirmed || snapshots.size() > 1 || EventHooks.onBlockPlace(actor, snapshots.getFirst(), face)) {
            level.restoringBlockSnapshots = true;
            try {
                for (var snapshot : snapshots.reversed()) {
                    if (!loaded(level, snapshot.getPos()) || !snapshot.restore(Block.UPDATE_ALL)) {
                        throw new IllegalStateException("World fluid placement rollback could not be confirmed");
                    }
                }
            } finally { level.restoringBlockSnapshots = false; }
            if (level.getBlockState(pos) != place.expected()) throw new IllegalStateException("Unconfirmed world placement");
            return false;
        }
        var snapshot = snapshots.getFirst();
        var current = level.getBlockState(pos);
        var finalFluid = current.getFluidState();
        if (!finalFluid.isSource() || finalFluid.getType() != source.getType()) {
            throw new IllegalStateException("Placement changed during protection event");
        }
        current.onPlace(level, pos, snapshot.getState(), false);
        level.markAndNotifyBlock(pos, level.getChunkAt(pos), snapshot.getState(), current, snapshot.getFlags(), 512);
        level.gameEvent(actor, net.minecraft.world.level.gameevent.GameEvent.FLUID_PLACE, pos);
        return true;
    }

    private static RouterFakePlayer actor(ModularRouterBlockEntity router, ServerLevel level, BlockPos pos) {
        var player = new RouterFakePlayer(router, level, router.getFakePlayer().getGameProfile());
        player.setPosRaw(pos.getX() + 0.5, pos.getY() + 0.5, pos.getZ() + 0.5);
        return player;
    }

    private static boolean loaded(ServerLevel level, BlockPos pos) {
        return level.isInWorldBounds(pos) && level.isLoaded(pos);
    }

    private static boolean canEdit(ServerLevel level, BlockPos pos, Direction face, RouterFakePlayer actor, ItemStack held) {
        return loaded(level, pos) && level.getWorldBorder().isWithinBounds(pos) && level.mayInteract(actor, pos)
                && actor.mayUseItemAt(pos, face, held);
    }

    private static boolean interact(ServerLevel level, BlockPos pos, Direction face, RouterFakePlayer actor, ItemStack held) {
        if (!canEdit(level, pos, face, actor, held)) return false;
        actor.setItemInHand(InteractionHand.MAIN_HAND, held);
        var event = CommonHooks.onRightClickBlock(actor, InteractionHand.MAIN_HAND, pos,
                new BlockHitResult(Vec3.atCenterOf(pos), face, pos, false));
        return !event.isCanceled() && !event.getUseItem().isFalse() && !event.getUseBlock().isFalse();
    }

    private static IFluidHandler port(Supplier<FluidStack> pickup, IntUnaryOperator place) {
        return new IFluidHandler() {
            public int getTanks() { return 0; }
            public FluidStack getFluidInTank(int slot) { return FluidStack.EMPTY; }
            public int getTankCapacity(int slot) { return 0; }
            public boolean isFluidValid(int slot, FluidStack stack) { return false; }
            public int fill(FluidStack stack, FluidAction action) { return place == null || !action.execute() ? 0 : place.applyAsInt(stack.getAmount()); }
            public FluidStack drain(FluidStack stack, FluidAction action) { return drain(stack.getAmount(), action); }
            public FluidStack drain(int amount, FluidAction action) {
                return pickup == null || amount != BUCKET || !action.execute() ? FluidStack.EMPTY : pickup.get();
            }
        };
    }
}
