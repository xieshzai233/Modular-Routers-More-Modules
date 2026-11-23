package io.github.xieshzai233.routerlogistics.integration;

import static org.junit.jupiter.api.Assertions.*;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import org.junit.jupiter.api.Test;

class ModuleDataPolicyTest {
    @Test void resetBlocksOnlyBalancesAndNonemptyJournalButAllowsDisposableRuntimeState() {
        var state = new CompoundTag();
        state.putInt("cursor", 3);
        state.putLong("timing_cooldown_until", 40);
        state.put("quarantine_target", new CompoundTag());
        assertFalse(ModuleDataPolicy.hasProtectedState(state));

        var pending = state.copy();
        var onePending = new ListTag();
        onePending.add(new CompoundTag());
        pending.put(TransferJournal.KEY, onePending);
        assertTrue(ModuleDataPolicy.hasProtectedState(pending));

        var archived = new CompoundTag();
        var oneArchived = new ListTag();
        oneArchived.add(new CompoundTag());
        archived.put(TransferJournal.ARCHIVE, oneArchived);
        assertTrue(ModuleDataPolicy.hasProtectedState(archived));

        var refund = new CompoundTag();
        refund.put(FluidRemainder.RETURN_ONLY, new CompoundTag());
        assertTrue(ModuleDataPolicy.hasProtectedState(refund));

        var legacy = new CompoundTag();
        legacy.put("held_fluid", new CompoundTag());
        assertTrue(ModuleDataPolicy.hasProtectedState(legacy));
    }

    @Test void anEmptyJournalDoesNotBlockResetButUnknownFutureStateFailsClosed() {
        var emptyJournal = new CompoundTag();
        emptyJournal.put(TransferJournal.KEY, new ListTag());
        assertFalse(ModuleDataPolicy.hasProtectedState(emptyJournal));
        var futureState = new CompoundTag();
        futureState.putString("future_critical_state", "unknown");
        assertTrue(ModuleDataPolicy.hasProtectedState(futureState));
    }
}
