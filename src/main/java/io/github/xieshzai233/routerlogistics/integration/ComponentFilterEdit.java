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
                .playToServer(SetSample.TYPE, SetSample.CODEC, (set, context) -> context.enqueueWork(() -> {
                    // The sample is copied from the server's own view of the player inventory; nothing is deserialized.
                    if (!(context.player() instanceof ServerPlayer player)) return;
                    if (player.containerMenu instanceof ComponentFilterMenu menu && menu.containerId == set.menuId()) {
                        menu.setSample(player, set.inventorySlot());
                    }
                }))
                .playToServer(SetMatch.TYPE, SetMatch.CODEC, (set, context) -> context.enqueueWork(() -> {
                    if (!(context.player() instanceof ServerPlayer player)) return;
                    if (player.containerMenu instanceof ComponentFilterMenu menu && menu.containerId == set.menuId()) {
                        menu.setMatch(player, set.settings());
                    }
                    // Always acknowledge so the screen can close or surface the stale error.
                    PacketDistributor.sendToPlayer(player, new Reply(set.menuId(), ComponentFilterEdit.Result.SAVED));
                }))
                .playToClient(Reply.TYPE, Reply.CODEC, (reply, context) -> context.enqueueWork(() -> clientReceiver.accept(reply)));
    }

    /** Copies the item from the given server-side inventory slot as the filter's ghost sample; -1 clears it. */
    public record SetSample(int menuId, int inventorySlot) implements CustomPacketPayload {
        private static final Type<SetSample> TYPE = new Type<>(id("component_sample_set"));
        private static final StreamCodec<RegistryFriendlyByteBuf, SetSample> CODEC = StreamCodec.composite(
                ByteBufCodecs.VAR_INT, SetSample::menuId, ByteBufCodecs.VAR_INT, SetSample::inventorySlot, SetSample::new);
        @Override public Type<SetSample> type() { return TYPE; }
    }

    public record SetMatch(int menuId, ComponentSampleMatch settings) implements CustomPacketPayload {
        private static final Type<SetMatch> TYPE = new Type<>(id("component_sample_match"));
        private static final StreamCodec<RegistryFriendlyByteBuf, SetMatch> CODEC = StreamCodec.composite(
                ByteBufCodecs.VAR_INT, SetMatch::menuId, ComponentSampleMatch.STREAM_CODEC, SetMatch::settings, SetMatch::new);
        @Override public Type<SetMatch> type() { return TYPE; }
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
