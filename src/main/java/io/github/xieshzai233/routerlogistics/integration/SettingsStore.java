package io.github.xieshzai233.routerlogistics.integration;

import io.github.xieshzai233.routerlogistics.logic.Quarantine;
import net.minecraft.core.component.DataComponents;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.CustomData;

final class SettingsStore {
    static final String STATE = "routerlogistics_state";
    private static final String QUARANTINE_PREFIX = "quarantine_";
    private SettingsStore() {}

    static CompoundTag config(ItemStack stack) {
        return stack.getOrDefault(DataComponents.CUSTOM_DATA, CustomData.EMPTY).copyTag().getCompound("routerlogistics_config");
    }

    public static CompoundTag state(ItemStack stack) {
        return stack.getOrDefault(DataComponents.CUSTOM_DATA, CustomData.EMPTY).copyTag().getCompound(STATE);
    }

    public static void saveState(ItemStack stack, CompoundTag state) {
        CustomData.update(DataComponents.CUSTOM_DATA, stack, data -> data.put(STATE, state.copy()));
    }

    static String quarantineKey(String targetKey) {
        return QUARANTINE_PREFIX + (targetKey == null ? "module" : targetKey);
    }

    public static Quarantine quarantine(ItemStack stack, String targetKey) {
        return quarantine(state(stack), targetKey);
    }

    static Quarantine quarantine(CompoundTag state, String targetKey) {
        CompoundTag entry = state.getCompound(quarantineKey(targetKey));
        if (entry.isEmpty()) return Quarantine.CLEAR;
        int strikes = Math.max(0, Math.min(Quarantine.MAX_STRIKES, entry.getInt("strikes")));
        Quarantine.Reason reason;
        try {
            reason = Quarantine.Reason.valueOf(entry.getString("reason"));
        } catch (IllegalArgumentException badName) {
            reason = Quarantine.Reason.NONE;
        }
        if (strikes == 0) return Quarantine.CLEAR;
        return new Quarantine(strikes, Math.max(0, entry.getLong("retry")),
                reason == Quarantine.Reason.NONE ? Quarantine.Reason.WRITE_THREW : reason);
    }

    public static void storeQuarantine(ItemStack stack, String targetKey, Quarantine quarantine) {
        CompoundTag state = state(stack);
        storeQuarantine(state, targetKey, quarantine);
        saveState(stack, state);
    }

    static void storeQuarantine(CompoundTag state, String targetKey, Quarantine quarantine) {
        String key = quarantineKey(targetKey);
        if (!quarantine.active()) {
            state.remove(key);
        } else {
            CompoundTag entry = new CompoundTag();
            entry.putInt("strikes", quarantine.strikes());
            entry.putLong("retry", quarantine.retryAt());
            entry.putString("reason", quarantine.reason().name());
            state.put(key, entry);
        }
    }

    public static Quarantine markFault(ItemStack stack, String targetKey, long now, Quarantine.Reason reason) {
        Quarantine next = Quarantine.fault(quarantine(stack, targetKey), now, reason);
        storeQuarantine(stack, targetKey, next);
        return next;
    }

    static void markFault(CompoundTag state, String targetKey, long now, Quarantine.Reason reason) {
        storeQuarantine(state, targetKey, Quarantine.fault(quarantine(state, targetKey), now, reason));
    }

    static boolean timingReady(CompoundTag state, long now, TimingSettings settings) {
        long last = state.getLong("timing_last_success");
        if (state.contains("timing_last_success") && last >= 0 && last <= now) {
            return now - last >= settings.cooldown();
        }
        state.remove("timing_last_success");
        long first = state.getLong("timing_first_attempt");
        if (!state.contains("timing_first_attempt") || first < 0 || first > now) {
            state.putLong("timing_first_attempt", now);
            first = now;
        }
        return now - first >= settings.delay();
    }

    static void timingSuccess(CompoundTag state, long now) {
        state.remove("timing_first_attempt");
        state.putLong("timing_last_success", now);
    }

    static void resetTimingIfRemoved(me.desht.modularrouters.block.tile.ModularRouterBlockEntity router, ItemStack stack, boolean installed) {
        if (installed || !(router.getLevel() instanceof net.minecraft.server.level.ServerLevel)) return;
        var state = state(stack);
        if (!state.contains("timing_first_attempt") && !state.contains("timing_last_success")) return;
        state.remove("timing_first_attempt");
        state.remove("timing_last_success");
        saveState(stack, state);
        router.setChanged();
    }
}
