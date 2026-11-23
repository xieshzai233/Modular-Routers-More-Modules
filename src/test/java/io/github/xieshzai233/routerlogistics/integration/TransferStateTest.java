package io.github.xieshzai233.routerlogistics.integration;

import static org.junit.jupiter.api.Assertions.*;

import io.github.xieshzai233.routerlogistics.logic.Quarantine;
import io.github.xieshzai233.routerlogistics.logic.SettingSpec;
import io.github.xieshzai233.routerlogistics.logic.TransferSettlement.Stage;
import me.desht.modularrouters.logic.settings.TransferDirection;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.Tag;
import org.junit.jupiter.api.Test;

class TransferStateTest {
    @Test void journalAndPauseSurviveTheSameStateCommit() {
        var state = new CompoundTag();
        String key = "minecraft:overworld/123/north";
        var sample = new CompoundTag();
        sample.putString("id", "minecraft:water");
        TransferJournal.record(state, key, TransferDirection.FROM_ROUTER, "fluid", Stage.DELIVERY_UNKNOWN, sample, 250, 10);
        SettingsStore.markFault(state, key, 10, Quarantine.Reason.WRITE_THREW);
        state.putInt("cursor", 2);
        state.putLong("timing_cooldown_until", 30);

        var reloaded = state.copy();
        assertTrue(SettingsStore.quarantine(reloaded, key).blocked(11));
        assertFalse(SettingsStore.quarantine(reloaded, "another target").blocked(11));
        assertEquals(2, reloaded.getInt("cursor"));
        assertEquals(30, reloaded.getLong("timing_cooldown_until"));
        var pending = reloaded.getList(TransferJournal.KEY, Tag.TAG_COMPOUND).getCompound(0);
        assertEquals(key, pending.getString("target"));
        assertEquals("minecraft:water", pending.getCompound("sample").getString("id"));
        assertEquals(250, pending.getLong("amount"));
        assertEquals("DELIVERY_UNKNOWN", pending.getString("stage"));
        SettingsStore.storeQuarantine(reloaded, key, Quarantine.CLEAR);
        assertEquals(1, reloaded.getList(TransferJournal.KEY, Tag.TAG_COMPOUND).size());
    }

    @Test void boundedJournalStopsNewWritesWithoutDroppingOldRecords() {
        var state = new CompoundTag();
        int records = 0;
        while (TransferJournal.hasRoom(state) && records < 100) {
            TransferJournal.record(state, "target", TransferDirection.TO_ROUTER, "fluid", Stage.DRAIN_UNKNOWN,
                    new CompoundTag(), ++records, 10);
        }
        var entries = state.copy().getList(TransferJournal.KEY, Tag.TAG_COMPOUND);
        assertFalse(TransferJournal.hasRoom(state));
        assertEquals(records, entries.size());
        assertEquals(1, entries.getCompound(0).getLong("amount"));
    }

    @Test void acknowledgementFreesSpaceWithoutReplayingOrRemovingAnotherBatch() {
        var state = new CompoundTag();
        while (TransferJournal.hasRoom(state)) {
            TransferJournal.record(state, "target", TransferDirection.FROM_ROUTER, "fluid", Stage.DELIVERY_UNKNOWN,
                    new CompoundTag(), 250, 10);
        }
        var first = TransferJournal.at(state, false, 0);
        var second = TransferJournal.at(state, false, 1);
        var reviewer = java.util.UUID.randomUUID();
        assertNull(TransferJournal.archive(state, 0, second, reviewer, 20));
        assertFalse(TransferJournal.hasRoom(state));
        assertNotNull(TransferJournal.archive(state, 0, first, reviewer, 20));
        assertTrue(TransferJournal.hasRoom(state));
        assertEquals(second, TransferJournal.at(state, false, 0));
        var archived = TransferJournal.at(state.copy(), true, 0);
        assertEquals(250, archived.getLong("amount"));
        assertEquals(reviewer, archived.getUUID("reviewer"));
        assertFalse(state.contains(FluidRemainder.RETURN_ONLY));
    }

    @Test void thresholdHasTheSameDefaultAndAcceptsExplicitZero() {
        var config = new CompoundTag();
        assertEquals(1, SettingSpec.defaultValue(SettingSpec.THRESHOLD));
        assertEquals(1, SettingsStore.read(config, SettingSpec.THRESHOLD));
        config.putInt("threshold", 0);
        assertEquals(0, SettingsStore.read(config, SettingSpec.THRESHOLD));
    }
}
