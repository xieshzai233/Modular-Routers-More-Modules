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
                .playToServer(SaveExact.TYPE, SaveExact.CODEC, (save, context) -> context.enqueueWork(() -> {
                    // The sample is copied from the server's own view of the player inventory; nothing is deserialized.
                    if (!(context.player() instanceof ServerPlayer player)) return;
                    var result = player.containerMenu instanceof ComponentFilterMenu menu && menu.containerId == save.menuId()
                            ? menu.saveExact(player, save.updateSample(), save.inventorySlot(), save.settings())
                            : Result.STALE;
                    PacketDistributor.sendToPlayer(player, new Reply(save.menuId(), result));
                }))
                .playToClient(Reply.TYPE, Reply.CODEC, (reply, context) -> context.enqueueWork(() -> clientReceiver.accept(reply)));
    }

    /**
     * One atomic exact-mode save. The sample and the settings travel together so a rejected half cannot leave the
     * filter in a mixed state; {@code inventorySlot} is a real player-inventory index (-1 clears the sample).
     */
    public record SaveExact(int menuId, boolean updateSample, int inventorySlot, ComponentSampleMatch settings)
            implements CustomPacketPayload {
        private static final Type<SaveExact> TYPE = new Type<>(id("component_sample_save"));
        private static final StreamCodec<RegistryFriendlyByteBuf, SaveExact> CODEC = StreamCodec.composite(
                ByteBufCodecs.VAR_INT, SaveExact::menuId,
                ByteBufCodecs.BOOL, SaveExact::updateSample,
                ByteBufCodecs.VAR_INT, SaveExact::inventorySlot,
                ComponentSampleMatch.STREAM_CODEC, SaveExact::settings, SaveExact::new);
        @Override public Type<SaveExact> type() { return TYPE; }
    }

    private static ResourceLocation id(String path) { return ResourceLocation.fromNamespaceAndPath(RouterLogistics.ID, path); }

    public enum Result {
        SAVED, STALE, LENGTH, ITEM, COMPONENT, CONTAINS_TYPE, FRAGMENT, NO_CODEC, VALUE, SAMPLE;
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
