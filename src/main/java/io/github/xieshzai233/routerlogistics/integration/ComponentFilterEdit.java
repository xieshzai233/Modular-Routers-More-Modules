package io.github.xieshzai233.routerlogistics.integration;

import io.github.xieshzai233.routerlogistics.RouterLogistics;
import java.util.Locale;
import java.util.function.Consumer;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.neoforge.network.PacketDistributor;
import net.neoforged.neoforge.network.codec.NeoForgeStreamCodecs;
import net.neoforged.neoforge.network.event.RegisterPayloadHandlersEvent;

public record ComponentFilterEdit(int menuId, ComponentRule rule) implements CustomPacketPayload {
    private static final Type<ComponentFilterEdit> TYPE = new Type<>(id("component_filter_edit"));
    private static final StreamCodec<RegistryFriendlyByteBuf, ComponentFilterEdit> CODEC = StreamCodec.composite(
            ByteBufCodecs.VAR_INT, ComponentFilterEdit::menuId, ComponentRule.STREAM_CODEC, ComponentFilterEdit::rule,
            ComponentFilterEdit::new);
    private static volatile Consumer<Reply> clientReceiver = reply -> {};

    @Override public Type<ComponentFilterEdit> type() { return TYPE; }

    public static void setClientReceiver(Consumer<Reply> receiver) { clientReceiver = receiver; }

    public static void register(RegisterPayloadHandlersEvent event) {
        event.registrar("1")
                .playToServer(TYPE, CODEC, (edit, context) -> context.enqueueWork(() -> {
                    if (!(context.player() instanceof ServerPlayer player)) return;
                    var result = player.containerMenu instanceof ComponentFilterMenu menu && menu.containerId == edit.menuId
                            ? menu.save(player, edit.rule) : Result.STALE;
                    PacketDistributor.sendToPlayer(player, new Reply(edit.menuId, result));
                }))
                .playToServer(Close.TYPE, Close.CODEC, (close, context) -> context.enqueueWork(() -> {
                    if (context.player() instanceof ServerPlayer player && player.containerMenu instanceof ComponentFilterMenu menu
                            && menu.containerId == close.menuId) menu.closeEditor(player);
                }))
                .playToClient(Reply.TYPE, Reply.CODEC, (reply, context) -> context.enqueueWork(() -> clientReceiver.accept(reply)));
    }

    private static ResourceLocation id(String path) { return ResourceLocation.fromNamespaceAndPath(RouterLogistics.ID, path); }

    public enum Result {
        SAVED, STALE, LENGTH, ITEM, COMPONENT, CONTAINS_TYPE, FRAGMENT, NO_CODEC, VALUE;
        public String key() { return name().toLowerCase(Locale.ROOT); }
        static Result forError(String key) { return valueOf(key.toUpperCase(Locale.ROOT)); }
    }

    public record Close(int menuId) implements CustomPacketPayload {
        private static final Type<Close> TYPE = new Type<>(id("component_filter_close"));
        private static final StreamCodec<RegistryFriendlyByteBuf, Close> CODEC =
                ByteBufCodecs.VAR_INT.map(Close::new, Close::menuId).cast();
        @Override public Type<Close> type() { return TYPE; }
    }

    public record Reply(int menuId, Result result) implements CustomPacketPayload {
        private static final Type<Reply> TYPE = new Type<>(id("component_filter_reply"));
        private static final StreamCodec<RegistryFriendlyByteBuf, Reply> CODEC = StreamCodec.composite(
                ByteBufCodecs.VAR_INT, Reply::menuId, NeoForgeStreamCodecs.enumCodec(Result.class), Reply::result, Reply::new);
        @Override public Type<Reply> type() { return TYPE; }
    }
}
