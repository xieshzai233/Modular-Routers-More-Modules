package io.github.xieshzai233.routerlogistics.integration;

import java.io.IOException;
import java.io.OutputStream;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.UUID;
import java.util.function.Function;
import java.util.function.Supplier;

import io.github.xieshzai233.routerlogistics.RouterLogistics;
import io.github.xieshzai233.routerlogistics.logic.Quarantine;
import io.github.xieshzai233.routerlogistics.logic.TransferSettlement;
import io.github.xieshzai233.routerlogistics.logic.TransferSettlement.Stage;
import me.desht.modularrouters.block.tile.ModularRouterBlockEntity;
import me.desht.modularrouters.logic.settings.TransferDirection;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.NbtIo;
import net.minecraft.nbt.Tag;

/** Diagnostic records are not inventory; acknowledgement cannot reissue any resource. */
final class TransferJournal {
    static final String KEY = "pending_transfers";
    static final String ARCHIVE = "archived_transfers";
    private static final int CAPACITY = 32;
    private static final int MAX_SAMPLE_BYTES = 2 * 1024;

    private TransferJournal() {}

    static boolean hasRoom(CompoundTag state) { return count(state, false) < CAPACITY; }

    static int count(CompoundTag state, boolean archived) {
        return state.getList(archived ? ARCHIVE : KEY, Tag.TAG_COMPOUND).size();
    }

    static CompoundTag at(CompoundTag state, boolean archived, int index) {
        var entries = state.getList(archived ? ARCHIVE : KEY, Tag.TAG_COMPOUND);
        return index < 0 || index >= entries.size() ? null : entries.getCompound(index).copy();
    }

    static CompoundTag archive(CompoundTag state, int index, CompoundTag expected, UUID reviewer, long now) {
        var entries = state.getList(KEY, Tag.TAG_COMPOUND);
        if (index < 0 || index >= entries.size() || !entries.getCompound(index).equals(expected)) return null;
        var archived = expected.copy();
        archived.putUUID("reviewer", reviewer);
        archived.putLong("archived_tick", now);
        var history = state.getList(ARCHIVE, Tag.TAG_COMPOUND);
        if (history.size() >= CAPACITY) history.remove(0);
        history.add(archived);
        entries.remove(index);
        state.put(KEY, entries);
        state.put(ARCHIVE, history);
        return archived;
    }

    static CompoundTag record(CompoundTag state, String remote, TransferDirection direction, String kind,
                              Stage stage, Supplier<? extends Tag> sample, long amount, long now) {
        var entry = new CompoundTag();
        entry.putUUID("id", UUID.randomUUID());
        entry.putString("target", remote == null ? "" : remote);
        entry.putString("direction", direction.name());
        entry.putString("resource", kind);
        entry.putString("stage", stage.name());
        entry.putLong("amount", Math.max(0, amount));
        entry.putLong("tick", now);
        try {
            Tag encoded = sample.get();
            if (encoded != null) entry.put("sample", fitSample(encoded));
        } catch (RuntimeException | IOException failure) {
            entry.putString("sample_error", failure.getClass().getSimpleName());
        }
        var journal = state.getList(KEY, Tag.TAG_COMPOUND);
        journal.add(entry);
        state.put(KEY, journal);
        return entry;
    }

    /** Bounded pre-write facts; no component codec is invoked on the successful transfer path. */
    static CompoundTag origin(ModularRouterBlockEntity router) {
        var origin = new CompoundTag();
        var pos = router.getBlockPos();
        origin.putString("dimension", router.nonNullLevel().dimension().location().toString());
        origin.putIntArray("pos", new int[]{pos.getX(), pos.getY(), pos.getZ()});
        var stack = router.getBufferItemStack();
        origin.putString("buffer_item", BuiltInRegistries.ITEM.getKey(stack.getItem()).toString());
        origin.putInt("buffer_count", stack.getCount());
        return origin;
    }

    static CompoundTag fault(ModularRouterBlockEntity router, CompoundTag state, CompoundTag origin,
                             String pauseKey, String remote, TransferDirection direction, String kind,
                             Stage stage, Supplier<? extends Tag> sample, long amount, RuntimeException fault) {
        long now = router.nonNullLevel().getGameTime();
        var entry = record(state, remote, direction, kind, stage, sample, amount, now);
        if (origin != null) {
            try { entry.put("router", origin.copy()); }
            catch (RuntimeException evidenceFailure) { entry.putString("origin_error", evidenceFailure.getClass().getSimpleName()); }
        }
        SettingsStore.markFault(state, pauseKey, now, Quarantine.Reason.WRITE_THREW);
        RouterLogistics.LOGGER.warn("{} transfer at {} to/from {}: {} ({}){}", kind, router.getBlockPos(), remote,
                stage, amount, hasRoom(state) ? "" : "; journal full, review the module journal to resume", fault);
        return entry;
    }

    static <S> void account(CompoundTag entry, TransferSettlement.Result<S> result, Function<S, Tag> encode) {
        try {
            if (result.request() != null) entry.put("request", fitSample(encode.apply(result.request())));
        } catch (RuntimeException | IOException failure) {
            entry.putString("request_error", failure.getClass().getSimpleName());
        }
        try {
            if (result.observedDrain() != null) entry.put("observed_drain", fitSample(encode.apply(result.observedDrain())));
        } catch (RuntimeException | IOException failure) {
            entry.putString("observed_drain_error", failure.getClass().getSimpleName());
        }
        entry.putLong("extracted", result.extracted());
        entry.putLong("delivered", result.delivered());
        entry.putLong("refunded", result.refunded());
    }

    private static Tag fitSample(Tag sample) throws IOException {
        if (!(sample instanceof CompoundTag compound)) {
            var minimal = new CompoundTag();
            minimal.putString("kind", sample.getClass().getSimpleName());
            minimal.putBoolean("truncated", true);
            return minimal;
        }
        var compact = new CompoundTag();
        if (compound.contains("id")) {
            String id = compound.getString("id");
            compact.putString("id", id.substring(0, Math.min(256, id.length())));
        }
        if (compound.contains("amount")) compact.putLong("amount", compound.getLong("amount"));
        try {
            var digest = MessageDigest.getInstance("SHA-256");
            var bounded = new BoundedDigestOutput(digest, MAX_SAMPLE_BYTES);
            NbtIo.writeCompressed(compound, bounded);
            compact.putString("fingerprint", java.util.HexFormat.of().formatHex(digest.digest()));
        } catch (IOException | NoSuchAlgorithmException | RuntimeException tooLargeOrUnencodable) {
            compact.putBoolean("truncated", true);
            compact.putString("encoding_error", tooLargeOrUnencodable.getClass().getSimpleName());
        }
        return compact;
    }

    private static final class BoundedDigestOutput extends OutputStream {
        private final MessageDigest digest;
        private final int limit;
        private int count;

        BoundedDigestOutput(MessageDigest digest, int limit) { this.digest = digest; this.limit = limit; }
        int count() { return count; }
        @Override public void write(int value) throws IOException {
            if (count == limit) throw new IOException("Evidence exceeds configured byte limit");
            digest.update((byte) value);
            count++;
        }
        @Override public void write(byte[] bytes, int offset, int length) throws IOException {
            if (length > limit - count) throw new IOException("Evidence exceeds configured byte limit");
            digest.update(bytes, offset, length);
            count += length;
        }
    }
}
