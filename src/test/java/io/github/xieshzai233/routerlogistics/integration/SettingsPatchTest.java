package io.github.xieshzai233.routerlogistics.integration;

import static org.junit.jupiter.api.Assertions.*;

import io.github.xieshzai233.routerlogistics.logic.SettingSpec;
import net.minecraft.nbt.CompoundTag;
import org.junit.jupiter.api.Test;

class SettingsPatchTest {
    @Test void staleIndependentEditsMergeWithoutReplayingTheWholeOldDraft() {
        var config = new CompoundTag();
        config.putInt("cooldown", 20);
        config.putInt("transfer_limit", 250);

        var firstPlayerPatch = new CompoundTag();
        firstPlayerPatch.putInt("cooldown", 60);
        assertTrue(SettingsStore.applyPatch(config, firstPlayerPatch, SettingSpec.Profile.FLUID_DISTRIBUTION));

        // This is the second client's stale draft: only the field it edited is transmitted.
        var secondPlayerPatch = new CompoundTag();
        secondPlayerPatch.putInt("transfer_limit", 100);
        assertTrue(SettingsStore.applyPatch(config, secondPlayerPatch, SettingSpec.Profile.FLUID_DISTRIBUTION));
        assertEquals(60, config.getInt("cooldown"));
        assertEquals(100, config.getInt("transfer_limit"));
    }

    @Test void staleEditToSameFieldIsRejectedWithoutBlockingIndependentFields() {
        var config = new CompoundTag();
        config.putInt("cooldown", 60);
        var expected = new CompoundTag();
        expected.putInt("cooldown", 20);
        expected.putInt("transfer_limit", 250);
        var patch = new CompoundTag();
        patch.putInt("cooldown", 40);
        patch.putInt("transfer_limit", 100);
        var result = SettingsStore.applyPatch(config, patch, SettingSpec.Profile.FLUID_DISTRIBUTION, expected, key -> false);
        assertTrue(result.conflict());
        assertTrue(result.changed());
        assertEquals(60, config.getInt("cooldown"));
        assertEquals(100, config.getInt("transfer_limit"));
    }

    @Test void targetPatchDoesNotReplaceUnmentionedTargetSettings() {
        var config = new CompoundTag();
        var targets = new CompoundTag();
        var first = new CompoundTag();
        first.putInt("weight", 2);
        first.putInt("other_future_field", 99);
        targets.put("target-a", first);
        config.put(SettingsStore.TARGETS, targets);

        var patch = new CompoundTag();
        var patchTargets = new CompoundTag();
        var oneTarget = new CompoundTag();
        oneTarget.putInt("weight", 7);
        patchTargets.put("target-a", oneTarget);
        patch.put(SettingsStore.TARGETS, patchTargets);
        assertTrue(SettingsStore.applyPatch(config, patch, SettingSpec.Profile.FLUID_DISTRIBUTION));
        var merged = config.getCompound(SettingsStore.TARGETS).getCompound("target-a");
        assertEquals(7, merged.getInt("weight"));
        assertEquals(99, merged.getInt("other_future_field"));
    }
}
