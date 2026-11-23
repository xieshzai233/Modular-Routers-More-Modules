package io.github.xieshzai233.routerlogistics.integration;

import java.util.UUID;
import java.util.function.Function;

import io.github.xieshzai233.routerlogistics.RouterLogistics;
import io.github.xieshzai233.routerlogistics.logic.Quarantine;
import io.github.xieshzai233.routerlogistics.logic.TransferSettlement;
import io.github.xieshzai233.routerlogistics.logic.TransferSettlement.Stage;
import me.desht.modularrouters.block.tile.ModularRouterBlockEntity;
import me.desht.modularrouters.logic.settings.TransferDirection;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.Tag;

/** Diagnostic records are not inventory; acknowledging them cannot reissue any resource. */
final class TransferJournal {
    static final String KEY = "pending_transfers";
    static final String ARCHIVE = "archived_transfers";
    private static final int CAPACITY = 32;

    private TransferJournal() {}

    static boolean hasRoom(CompoundTag state) { return count(state, false) < CAPACITY; }

    static int count(CompoundTag state, boolean archived) {
        return state.getList(archived ? ARCHIVE : KEY, Tag.TAG_COMPOUND).size();
    }

    static CompoundTag at(CompoundTag state, boolean archived, int index) {
        var entries = state.getList(archived ? ARCHIVE : KEY, Tag.TAG_COMPOUND);
        return index < 0 || index >= entries.size() ? null : entries.getCompound(index).copy();
    }

    /** Compare the entire reviewed record, including legacy entries without IDs. */
    static CompoundTag archive(CompoundTag state, int index, CompoundTag expected, UUID reviewer, long now) {
        var entries = state.getList(KEY, Tag.TAG_COMPOUND);
        if (index < 0 || index >= entries.size() || !entries.getCompound(index).equals(expected)) return null;
        var archived = expected.copy();
        archived.putUUID("reviewer", reviewer);
        archived.putLong("archived_tick", now);
        var history = state.getList(ARCHIVE, Tag.TAG_COMPOUND);
        if (history.size() >= CAPACITY) RouterLogistics.LOGGER.info("Evicting acknowledged transfer from module history: {}", history.remove(0));
        history.add(archived);
        entries.remove(index);
        state.put(KEY, entries);
        state.put(ARCHIVE, history);
        return archived;
    }

    static CompoundTag record(CompoundTag state, String remote, TransferDirection direction, String kind,
                              Stage stage, Tag sample, long amount, long now) {
        var entry = new CompoundTag();
        entry.putUUID("id", UUID.randomUUID());
        entry.putString("target", remote == null ? "" : remote);
        entry.putString("direction", direction.name());
        entry.putString("resource", kind);
        entry.putString("stage", stage.name());
        entry.put("sample", sample.copy());
        entry.putLong("amount", amount);
        entry.putLong("tick", now);
        var journal = state.getList(KEY, Tag.TAG_COMPOUND);
        journal.add(entry);
        state.put(KEY, journal);
        return entry;
    }

    static CompoundTag origin(ModularRouterBlockEntity router) {
        var origin = new CompoundTag();
        var pos = router.getBlockPos();
        origin.putString("dimension", router.nonNullLevel().dimension().location().toString());
        origin.putIntArray("pos", new int[]{pos.getX(), pos.getY(), pos.getZ()});
        var stack = router.getBufferItemStack();
        origin.putString("buffer_item", BuiltInRegistries.ITEM.getKey(stack.getItem()).toString());
        origin.putInt("buffer_count", stack.getCount());
        if (!stack.isEmpty()) {
            var snapshot = stack.saveOptional(router.nonNullLevel().registryAccess());
            origin.put("buffer_before", snapshot);
            try {
                var digest = java.security.MessageDigest.getInstance("SHA-256")
                        .digest(snapshot.toString().getBytes(java.nio.charset.StandardCharsets.UTF_8));
                origin.putString("buffer_fingerprint", java.util.HexFormat.of().formatHex(digest));
            } catch (java.security.NoSuchAlgorithmException impossible) {
                throw new AssertionError(impossible);
            }
        }
        return origin;
    }

    static CompoundTag fault(ModularRouterBlockEntity router, CompoundTag state, CompoundTag origin, String pauseKey, String remote,
                             TransferDirection direction, String kind, Stage stage, Tag sample,
                             long amount, RuntimeException fault) {
        long now = router.nonNullLevel().getGameTime();
        var entry = record(state, remote, direction, kind, stage, sample, amount, now);
        entry.put("router", origin);
        SettingsStore.markFault(state, pauseKey, now, Quarantine.Reason.WRITE_THREW);
        RouterLogistics.LOGGER.warn("{} transfer at {} to/from {}: {} ({}){}", kind, router.getBlockPos(), remote,
                stage, amount, hasRoom(state) ? "" : "; journal full, review the module journal to resume", fault);
        return entry;
    }

    static <S> void account(CompoundTag entry, TransferSettlement.Result<S> result, Function<S, Tag> encode) {
        if (result.request() != null) entry.put("request", encode.apply(result.request()));
        if (result.observedDrain() != null) entry.put("observed_drain", encode.apply(result.observedDrain()));
        entry.putLong("extracted", result.extracted());
        entry.putLong("delivered", result.delivered());
        entry.putLong("refunded", result.refunded());
    }
}
