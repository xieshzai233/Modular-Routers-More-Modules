package io.github.xieshzai233.routerlogistics.integration;

import java.util.WeakHashMap;

import io.github.xieshzai233.routerlogistics.RouterLogistics;
import io.github.xieshzai233.routerlogistics.logic.SettingSpec;
import me.desht.modularrouters.container.ModuleMenu;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.network.handling.IPayloadContext;
import net.neoforged.fml.loading.FMLEnvironment;
import net.neoforged.api.distmarker.Dist;

/** The server owns selection and confirmation; clients never supply or edit journal records. */
public record JournalPayload(int window, int action) implements CustomPacketPayload {
    public static final int NEXT_PENDING = 0, NEXT_ARCHIVED = 1, ACKNOWLEDGE = 2;
    public static final Type<JournalPayload> TYPE = new Type<>(ResourceLocation.fromNamespaceAndPath(RouterLogistics.ID, "journal"));
    public static final StreamCodec<RegistryFriendlyByteBuf, JournalPayload> CODEC = StreamCodec.composite(
            ByteBufCodecs.VAR_INT, JournalPayload::window, ByteBufCodecs.VAR_INT, JournalPayload::action, JournalPayload::new);
    private static final WeakHashMap<ModuleMenu, Review> REVIEWS = new WeakHashMap<>();
    private record Review(ItemStack stack, boolean archived, int index, CompoundTag record, boolean armed) {}

    @Override public Type<JournalPayload> type() { return TYPE; }

    public static void handle(JournalPayload request, IPayloadContext context) {
        context.enqueueWork(() -> apply(request, context));
    }

    private static void apply(JournalPayload request, IPayloadContext context) {
        var player = context.player();
        if (!(player.containerMenu instanceof ModuleMenu menu) || menu.containerId != request.window() || !menu.stillValid(player)) return;
        var router = menu.getRouter();
        if (router == null ? menu.getLocator().hand() == null : router.getLevel() != player.level()
                || player.distanceToSqr(router.getBlockPos().getX() + 0.5, router.getBlockPos().getY() + 0.5,
                router.getBlockPos().getZ() + 0.5) > 64 || !router.isPermitted(player)) return;
        var stack = menu.getLocator().getModuleStack(player);
        var profile = SettingsStore.profile(stack.getItem());
        if (profile == null || profile == SettingSpec.Profile.TIMER) return;
        var reply = new CompoundTag();
        reply.putInt("window", request.window());
        var state = SettingsStore.state(stack);
        var review = REVIEWS.get(menu);
        if (review != null && review.stack() != stack) review = null;

        switch (request.action()) {
            case NEXT_PENDING, NEXT_ARCHIVED -> {
                boolean archived = request.action() == NEXT_ARCHIVED;
                int count = TransferJournal.count(state, archived);
                int index = count == 0 ? -1 : review != null && review.archived() == archived ? (review.index() + 1) % count : 0;
                var entry = TransferJournal.at(state, archived, index);
                review = entry == null ? null : new Review(stack, archived, index, entry, false);
                reply.putString("status", entry == null ? "empty" : "viewing");
            }
            case ACKNOWLEDGE -> {
                if (review == null || review.archived()) {
                    reply.putString("status", "review_first");
                } else if (!review.record().equals(TransferJournal.at(state, false, review.index()))) {
                    reply.putString("status", "changed");
                    review = null;
                } else if (!review.armed()) {
                    review = new Review(stack, false, review.index(), review.record(), true);
                    reply.putString("status", "confirm");
                } else {
                    var archived = TransferJournal.archive(state, review.index(), review.record(), player.getUUID(), player.level().getGameTime());
                    if (archived == null) return;
                    SettingsStore.saveState(stack, state);
                    if (router != null) router.setChanged();
                    else player.getInventory().setChanged();
                    RouterLogistics.LOGGER.info("{} acknowledged transfer: {}", player.getUUID(), archived);
                    review = null;
                    reply.putString("status", "acknowledged");
                }
            }
            default -> { return; }
        }
        reply.putInt("pending", TransferJournal.count(state, false));
        reply.putInt("archived", TransferJournal.count(state, true));
        if (review == null) REVIEWS.remove(menu);
        else {
            REVIEWS.put(menu, review);
            reply.putBoolean("history", review.archived());
            reply.putInt("index", review.index() + 1);
            reply.put("entry", summary(review.record()));
        }
        context.reply(new Reply(reply));
    }

    /** Do not copy arbitrary full registry-component NBT to the client. */
    private static CompoundTag summary(CompoundTag entry) {
        var view = new CompoundTag();
        for (String key : new String[]{"target", "direction", "resource", "stage", "candidate_targets", "amount", "tick",
                "extracted", "delivered", "refunded", "archived_tick"}) {
            if (entry.contains(key)) view.put(key, entry.get(key).copy());
        }
        var origin = entry.getCompound("router");
        if (!origin.isEmpty()) {
            var location = new CompoundTag();
            for (String key : new String[]{"dimension", "pos", "buffer_item", "buffer_count", "buffer_fingerprint"}) {
                if (origin.contains(key)) location.put(key, origin.get(key).copy());
            }
            view.put("router", location);
        }
        for (String key : new String[]{"sample", "request", "observed_drain"}) {
            var source = entry.getCompound(key);
            if (!source.isEmpty()) {
                var sample = new CompoundTag();
                sample.putString("id", source.getString("id"));
                sample.putLong("amount", source.getLong("amount"));
                view.put(key, sample);
            }
        }
        return view;
    }

    public record Reply(CompoundTag view) implements CustomPacketPayload {
        public static final Type<Reply> TYPE = new Type<>(ResourceLocation.fromNamespaceAndPath(RouterLogistics.ID, "journal_reply"));
        public static final StreamCodec<RegistryFriendlyByteBuf, Reply> CODEC = SettingsPayload.TAG.map(Reply::new, Reply::view);
        @Override public Type<Reply> type() { return TYPE; }
        public static void handle(Reply message, IPayloadContext context) {
            context.enqueueWork(() -> {
                if (FMLEnvironment.dist == Dist.CLIENT) {
                    io.github.xieshzai233.routerlogistics.client.JournalClient.receive(message.view());
                }
            });
        }
    }
}
