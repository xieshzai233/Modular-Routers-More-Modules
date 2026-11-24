package io.github.xieshzai233.routerlogistics.integration;

import static org.junit.jupiter.api.Assertions.*;

import io.github.xieshzai233.routerlogistics.logic.Quarantine;
import io.github.xieshzai233.routerlogistics.logic.TransferSettlement.Stage;
import me.desht.modularrouters.logic.settings.TransferDirection;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.Tag;
import org.junit.jupiter.api.Test;

class TransferStateTest {
    @Test void journalCompactsSamplesInsteadOfRetainingFullComponentNbt() {
        var sample = new CompoundTag();
        sample.putString("id", "minecraft:water");
        sample.putInt("amount", 250);
        sample.putString("large_component_payload", "x".repeat(12_000));
        var entry = TransferJournal.describe( "target", TransferDirection.TO_ROUTER, "fluid",
                Stage.DRAIN_UNKNOWN, () -> sample, 250, 10);
        var saved = entry.getCompound("sample");
        assertEquals("minecraft:water", saved.getString("id"));
        assertEquals(250, saved.getLong("amount"));
        assertFalse(saved.contains("large_component_payload"));
        assertTrue(saved.getString("fingerprint").length() == 64);
        assertTrue(entry.toString().length() < 512);
    }

    @Test void evidenceEncodingFailureCannotEscapeAfterASettledTransfer() {
        var entry = new CompoundTag();
        var result = new io.github.xieshzai233.routerlogistics.logic.TransferSettlement.Result<>(250, 100, 150, null, null,
                new TestBatch("water", 250), new TestBatch("water", 250));
        assertDoesNotThrow(() -> TransferJournal.account(entry, result,
                stack -> { throw new IllegalStateException("sample encoder failed"); }));
        assertEquals(250, entry.getLong("extracted"));
        assertEquals(100, entry.getLong("delivered"));
        assertEquals(150, entry.getLong("refunded"));
        assertTrue(entry.contains("request_error"));
        assertTrue(entry.contains("observed_drain_error"));
    }

    private record TestBatch(String kind, long amount) {}

    @Test void cooldownIsFixedAndNotExtendedByOldSettings() {
        var state = new CompoundTag();
        state.putLong("timing_cooldown_until", 9000);
        assertTrue(SettingsStore.timingReady(state, 100));
        state.putLong("timing_last_success", 100);
        assertFalse(SettingsStore.timingReady(state, 119));
        assertTrue(SettingsStore.timingReady(state, 120));
    }

    @Test void legacyFaultHistoryDoesNotAffectFiniteBackoff() {
        var state = new CompoundTag();
        var history = new net.minecraft.nbt.ListTag();
        for (int i = 0; i < 32; i++) history.add(new CompoundTag());
        state.put(TransferJournal.KEY, history);
        SettingsStore.markFault(state, "tank", 100, Quarantine.Reason.WRITE_THREW);
        assertTrue(SettingsStore.quarantine(state, "tank").blocked(199));
        assertFalse(SettingsStore.quarantine(state, "tank").blocked(200));
        assertFalse(SettingsStore.quarantine(state, "other").blocked(100));
    }
}
