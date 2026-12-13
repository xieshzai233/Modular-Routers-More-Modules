package io.github.xieshzai233.routerlogistics.integration;

import static org.junit.jupiter.api.Assertions.*;

import io.github.xieshzai233.routerlogistics.logic.Quarantine;
import io.github.xieshzai233.routerlogistics.logic.TransferSettlement;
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

    @Test void faultRecordIncludesAccountingBeforeLogging() {
        var result = TransferSettlement.move(250, Integer::longValue, Integer::equals,
                amount -> amount, amount -> 100, amount -> 50, (stack, amount) -> amount.intValue());
        var entry = TransferJournal.describeSettlement("tank", TransferDirection.TO_ROUTER, "chemical",
                result, amount -> {
                    var tag = new CompoundTag();
                    tag.putLong("Amount", amount);
                    return tag;
                }, 10);
        assertEquals("REFUND_REFUSED", entry.getString("stage"));
        assertEquals(100, entry.getLong("amount"));
        assertEquals(250, entry.getCompound("request").getLong("amount"));
        assertEquals(250, entry.getCompound("observed_drain").getLong("amount"));
        assertEquals(250, entry.getLong("extracted"));
        assertEquals(100, entry.getLong("delivered"));
        assertEquals(50, entry.getLong("refunded"));
    }

    private record TestBatch(String kind, long amount) {}

    @Test void initialDelayRunsOnceAndOnlySuccessStartsCooldown() {
        var state = new CompoundTag();
        var settings = new TimingSettings(5, 30);
        state.putLong("timing_cooldown_until", 9000);  // old deadline is not a new timer
        assertFalse(SettingsStore.timingReady(state, 100, settings));
        assertFalse(SettingsStore.timingReady(state.copy(), 104, settings));
        assertTrue(SettingsStore.timingReady(state, 105, settings));
        assertTrue(SettingsStore.timingReady(state, 106, settings)); // attempt at 105 did not succeed
        SettingsStore.timingSuccess(state, 106);
        assertFalse(SettingsStore.timingReady(state, 135, settings));
        assertTrue(SettingsStore.timingReady(state, 136, settings));
    }

    @Test void timingDefaultsAndIndependentEditsAreStable() {
        assertEquals(new TimingSettings(0, 20), TimingSettings.DEFAULT);
        assertEquals(new TimingSettings(0, TimingSettings.MAX_TICKS), new TimingSettings(-2, Integer.MAX_VALUE));
        var current = new TimingSettings(10, 40);
        var edited = TimingEdit.merge(current, TimingEdit.DELAY, new TimingSettings(10, 20), new TimingSettings(15, 20));
        assertEquals(new TimingSettings(15, 40), edited.values());
        assertFalse(edited.conflict());
        var conflict = TimingEdit.merge(current, TimingEdit.DELAY, TimingSettings.DEFAULT, new TimingSettings(15, 20));
        assertEquals(current, conflict.values());
        assertTrue(conflict.conflict());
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
