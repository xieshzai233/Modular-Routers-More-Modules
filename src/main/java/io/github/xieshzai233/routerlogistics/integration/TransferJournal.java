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
    private static final int MAX_SAMPLE_BYTES = 2 * 1024;
    private TransferJournal() {}

    static CompoundTag describe(String remote, TransferDirection direction, String kind,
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
        return entry;
    }

    /** Capture pre-write facts now, but allocate diagnostic NBT only on failure. */
    static Supplier<CompoundTag> origin(ModularRouterBlockEntity router) {
        var dimension = router.nonNullLevel().dimension().location();
        var pos = router.getBlockPos().immutable();
        var stack = router.getBufferItemStack();
        var item = stack.getItem();
        int count = stack.getCount();
        return () -> {
            var tag = new CompoundTag();
            tag.putString("dimension", dimension.toString());
            tag.putIntArray("pos", new int[]{pos.getX(), pos.getY(), pos.getZ()});
            tag.putString("buffer_item", BuiltInRegistries.ITEM.getKey(item).toString());
            tag.putInt("buffer_count", count);
            return tag;
        };
    }

    static <S> CompoundTag describeSettlement(String remote, TransferDirection direction, String kind,
                                               TransferSettlement.Result<S> result, Function<S, Tag> encode, long now) {
        var pending = result.pending();
        var entry = describe(remote, direction, kind, pending.stage(), () -> encode.apply(pending.sample()),
                pending.amount(), now);
        account(entry, result, encode);
        return entry;
    }

    static <S> void settlementFault(ModularRouterBlockEntity router, CompoundTag state, Supplier<CompoundTag> origin,
                                    String pauseKey, String remote, TransferDirection direction, String kind,
                                    TransferSettlement.Result<S> result, Function<S, Tag> encode) {
        long now = router.nonNullLevel().getGameTime();
        var entry = describeSettlement(remote, direction, kind, result, encode, now);
        logFault(state, origin, pauseKey, now, entry, result.fault());
    }

    static void fault(ModularRouterBlockEntity router, CompoundTag state, Supplier<CompoundTag> origin,
                      String pauseKey, String remote, TransferDirection direction, String kind,
                      Stage stage, Supplier<? extends Tag> sample, long amount, RuntimeException fault) {
        long now = router.nonNullLevel().getGameTime();
        var entry = describe(remote, direction, kind, stage, sample, amount, now);
        logFault(state, origin, pauseKey, now, entry, fault);
    }

    private static void logFault(CompoundTag state, Supplier<CompoundTag> origin, String pauseKey, long now,
                                 CompoundTag entry, RuntimeException fault) {
        if (origin != null) {
            try { entry.put("router", origin.get()); }
            catch (RuntimeException evidenceFailure) { entry.putString("origin_error", evidenceFailure.getClass().getSimpleName()); }
        }
        SettingsStore.markFault(state, pauseKey, now, Quarantine.Reason.WRITE_THREW);
        entry.putString("failure", fault.getClass().getSimpleName());
        RouterLogistics.LOGGER.warn("Router Logistics transfer fault (not replayed): {}", entry);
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
        if (compound.contains("Amount")) compact.putLong("amount", compound.getLong("Amount"));
        else if (compound.contains("amount")) compact.putLong("amount", compound.getLong("amount"));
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
