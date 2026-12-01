package io.github.xieshzai233.routerlogistics.integration;

import io.github.xieshzai233.routerlogistics.RouterLogistics;
import me.desht.modularrouters.block.tile.ModularRouterBlockEntity;
import me.desht.modularrouters.container.ModuleMenu;
import me.desht.modularrouters.item.augment.AugmentItem.AugmentCounter;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.chat.Component;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import net.neoforged.neoforge.network.PacketDistributor;
import net.neoforged.neoforge.network.event.RegisterPayloadHandlersEvent;
import net.neoforged.neoforge.network.handling.IPayloadContext;

/** An edit affects only these two fields, never the host's settings or runtime state. */
public record TimingEdit(int menuId, int fieldMask, TimingSettings expected, TimingSettings update) implements CustomPacketPayload {
    public static final int DELAY = 1, COOLDOWN = 2;
    private static final Type<TimingEdit> TYPE = new Type<>(ResourceLocation.fromNamespaceAndPath(RouterLogistics.ID, "timing_edit"));
    private static final StreamCodec<RegistryFriendlyByteBuf, TimingEdit> CODEC = StreamCodec.composite(
            ByteBufCodecs.VAR_INT, TimingEdit::menuId, ByteBufCodecs.VAR_INT, TimingEdit::fieldMask,
            TimingSettings.STREAM_CODEC, TimingEdit::expected, TimingSettings.STREAM_CODEC, TimingEdit::update, TimingEdit::new);

    @Override public Type<TimingEdit> type() { return TYPE; }

    /** Installed during client setup; the integration package stays free of client classes. */
    private static volatile java.util.function.Consumer<Rejected> clientReceiver = rejected -> {};

    public static void setClientReceiver(java.util.function.Consumer<Rejected> receiver) { clientReceiver = receiver; }

    public static void register(RegisterPayloadHandlersEvent event) {
        event.registrar("1")
                .playToServer(TYPE, CODEC, TimingEdit::handle)
                .playToClient(Rejected.TYPE, Rejected.CODEC,
                        (rejected, context) -> context.enqueueWork(() -> clientReceiver.accept(rejected)));
    }

    private static void handle(TimingEdit edit, IPayloadContext context) {
        context.enqueueWork(() -> edit.apply(context));
    }

    private void apply(IPayloadContext context) {
        var player = context.player();
        if (!(player.containerMenu instanceof ModuleMenu menu) || menu.containerId != menuId || !menu.stillValid(player)) return;
        var type = menu.getType();
        if (type != RouterLogistics.LOGISTICS_MENU.get() && type != RouterLogistics.DISTRIBUTION_MENU.get()
                && type != RouterLogistics.FLUID_MENU.get()) return;
        var router = menu.getRouter();
        if (router == null && menu.getLocator().hand() == null) return;
        if (router != null && (router.getLevel() != player.level() || !router.isPermitted(player)
                || player.distanceToSqr(router.getBlockPos().getX() + 0.5, router.getBlockPos().getY() + 0.5,
                router.getBlockPos().getZ() + 0.5) > 64)) return;
        var stack = menu.getLocator().getModuleStack(player);
        if (!(stack.getItem() instanceof me.desht.modularrouters.item.module.ModuleItem module)
                || RouterLogistics.TIMING_AUGMENT.get().getMaxAugments(module) == 0
                || new AugmentCounter(stack).getAugmentCount(RouterLogistics.TIMING_AUGMENT.get()) <= 0) return;
        var current = TimingSettings.read(stack);
        var merged = merge(current, fieldMask, expected, update);
        if (!merged.values().equals(current)) {
            TimingSettings.save(stack, merged.values());
            if (router != null) router.setChanged();
            else player.getInventory().setChanged();
        }
        if (merged.conflict()) {
            player.displayClientMessage(Component.translatable("gui.mr_more_modules.timing.conflict"), false);
            // Return the winning values so the editing client resyncs instead of resending its stale draft forever.
            net.neoforged.neoforge.network.PacketDistributor.sendToPlayer(
                    (net.minecraft.server.level.ServerPlayer) player, new Rejected(menu.containerId, merged.values()));
        }
    }

    public record Rejected(int menuId, TimingSettings values) implements CustomPacketPayload {
        private static final Type<Rejected> TYPE = new Type<>(ResourceLocation.fromNamespaceAndPath(RouterLogistics.ID, "timing_rejected"));
        private static final StreamCodec<RegistryFriendlyByteBuf, Rejected> CODEC = StreamCodec.composite(
                ByteBufCodecs.VAR_INT, Rejected::menuId, TimingSettings.STREAM_CODEC, Rejected::values, Rejected::new);
        @Override public Type<Rejected> type() { return TYPE; }
    }

    record Merge(TimingSettings values, boolean conflict) {}

    static Merge merge(TimingSettings current, int mask, TimingSettings expected, TimingSettings update) {
        if (mask == 0 || (mask & ~(DELAY | COOLDOWN)) != 0) return new Merge(current, false);
        boolean delayConflict = (mask & DELAY) != 0 && current.delay() != expected.delay() && current.delay() != update.delay();
        boolean cooldownConflict = (mask & COOLDOWN) != 0 && current.cooldown() != expected.cooldown() && current.cooldown() != update.cooldown();
        return new Merge(new TimingSettings(
                (mask & DELAY) != 0 && !delayConflict ? update.delay() : current.delay(),
                (mask & COOLDOWN) != 0 && !cooldownConflict ? update.cooldown() : current.cooldown()), delayConflict || cooldownConflict);
    }
}
