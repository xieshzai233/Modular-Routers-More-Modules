package io.github.xieshzai233.routerlogistics.integration;

import io.github.xieshzai233.routerlogistics.RouterLogistics;
import io.github.xieshzai233.routerlogistics.logic.Quarantine;
import io.github.xieshzai233.routerlogistics.logic.TransferSettlement.Stage;
import me.desht.modularrouters.block.tile.ModularRouterBlockEntity;
import me.desht.modularrouters.logic.settings.TransferDirection;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;

/** Diagnostic records are deliberately separate from usable stock. Never replay an unresolved write. */
final class TransferJournal {
    static final String KEY = "pending_transfers";
    private static final int CAPACITY = 32;

    private TransferJournal() {}

    static boolean hasRoom(CompoundTag state) {
        return state.getList(KEY, Tag.TAG_COMPOUND).size() < CAPACITY;
    }

    static void record(CompoundTag state, String remote, TransferDirection direction, String kind,
                       Stage stage, Tag sample, long amount, long now) {
        var entry = new CompoundTag();
        entry.putString("target", remote == null ? "" : remote);
        entry.putString("direction", direction.name());
        entry.putString("resource", kind);
        entry.putString("stage", stage.name());
        entry.put("sample", sample.copy());
        entry.putLong("amount", amount);
        entry.putLong("tick", now);
        ListTag journal = state.getList(KEY, Tag.TAG_COMPOUND);
        journal.add(entry);
        state.put(KEY, journal);
    }

    static void fault(ModularRouterBlockEntity router, CompoundTag state, String pauseKey, String remote,
                      TransferDirection direction, String kind, Stage stage, Tag sample,
                      long amount, RuntimeException fault) {
        long now = router.nonNullLevel().getGameTime();
        record(state, remote, direction, kind, stage, sample, amount, now);
        SettingsStore.markFault(state, pauseKey, now, Quarantine.Reason.WRITE_THREW);
        RouterLogistics.LOGGER.warn("{} transfer at {} to/from {}: {} ({}){}", kind, router.getBlockPos(), remote,
                stage, amount, hasRoom(state) ? "" : "; journal full, module paused pending review", fault);
    }
}
