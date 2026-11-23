package io.github.xieshzai233.routerlogistics.integration;

import io.github.xieshzai233.routerlogistics.logic.Quarantine;
import io.github.xieshzai233.routerlogistics.logic.SettingSpec;
import net.minecraft.core.component.DataComponents;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.CustomData;

/** One place for reading, writing and clamping module settings and fault quarantines. */
public final class SettingsStore {
    static final String CONFIG = LogisticsModule.CONFIG;
    static final String STATE = LogisticsModule.STATE;
    static final String TARGETS = "targets";
    private static final String QUARANTINE_PREFIX = "quarantine_";

    private SettingsStore() {}

    public static SettingSpec.Profile profile(Item item) {
        if (item instanceof LogisticsModule module) {
            return switch (module.kind()) {
                case TIMER -> SettingSpec.Profile.TIMER;
                case FLUID -> SettingSpec.Profile.FLUID_DISTRIBUTION;
            };
        }
        if (item instanceof FluidModule3) return SettingSpec.Profile.FLUID_MK3;
        if (item instanceof ChemicalModuleOptions chemical) {
            return chemical.isDistribution() ? SettingSpec.Profile.CHEMICAL_DISTRIBUTION : SettingSpec.Profile.CHEMICAL_SINGLE;
        }
        return null;
    }

    public static CompoundTag config(ItemStack stack) {
        return stack.getOrDefault(DataComponents.CUSTOM_DATA, CustomData.EMPTY).copyTag().getCompound(CONFIG);
    }

    public static CompoundTag state(ItemStack stack) {
        return stack.getOrDefault(DataComponents.CUSTOM_DATA, CustomData.EMPTY).copyTag().getCompound(STATE);
    }

    public static void saveConfig(ItemStack stack, CompoundTag config) {
        CustomData.update(DataComponents.CUSTOM_DATA, stack, data -> data.put(CONFIG, config.copy()));
    }

    public static void saveState(ItemStack stack, CompoundTag state) {
        CustomData.update(DataComponents.CUSTOM_DATA, stack, data -> data.put(STATE, state.copy()));
    }

    public static void bumpRevision(CompoundTag config) {
        config.putLong("revision", config.getLong("revision") + 1);
    }

    public static int read(CompoundTag tag, String key, int fallback) {
        return tag.contains(key) ? tag.getInt(key) : fallback;
    }

    public static int read(CompoundTag tag, SettingSpec.Field field) {
        return field.clamp(read(tag, field.key(), SettingSpec.defaultValue(field)));
    }

    public static boolean readBoolean(CompoundTag tag, String key) {
        return tag.getBoolean(key);
    }

    /** "below" used to be a boolean; it is a 0/1 choice now, so accept both encodings. */
    public static boolean readBelow(CompoundTag tag) {
        return tag.getInt("below") == 1 || tag.getBoolean("below");
    }

    public static void write(CompoundTag tag, SettingSpec.Field field, int value) {
        int clamped = field.clamp(value);
        if (field.type() == SettingSpec.Type.BOOL) tag.putBoolean(field.key(), clamped != 0);
        else tag.putInt(field.key(), clamped);
    }

    public static CompoundTag targetTag(CompoundTag config, String key) {
        return config.getCompound(TARGETS).getCompound(key);
    }

    public static boolean applyPatch(CompoundTag config, CompoundTag patch, SettingSpec.Profile profile) {
        return applyPatch(config, patch, profile, null, ignored -> true).changed();
    }

    record PatchResult(boolean changed, boolean conflict) {
        PatchResult merge(PatchResult other) { return new PatchResult(changed || other.changed, conflict || other.conflict); }
    }

    static PatchResult applyPatch(CompoundTag config, CompoundTag patch, SettingSpec.Profile profile,
                                  CompoundTag expected, java.util.function.Predicate<String> validTarget) {
        var result = applyFields(config, patch, expected, SettingSpec.global(profile));
        var targets = patch.getCompound(TARGETS);
        for (String key : targets.getAllKeys()) {
            if (!validTarget.test(key)) {
                result = result.merge(new PatchResult(false, true));
                continue;
            }
            var current = targetTag(config, key);
            var targetResult = applyFields(current, targets.getCompound(key),
                    expected == null ? null : targetTag(expected, key), SettingSpec.target(profile));
            if (targetResult.changed()) storeTargetTag(config, key, current);
            result = result.merge(targetResult);
        }
        return result;
    }

    private static PatchResult applyFields(CompoundTag current, CompoundTag patch, CompoundTag expected,
                                           java.util.List<SettingSpec.Field> fields) {
        boolean changed = false, conflict = false;
        for (var field : fields) {
            String key = field.key();
            if (!patch.contains(key, net.minecraft.nbt.Tag.TAG_ANY_NUMERIC)) continue;
            int value = field.clamp(patch.getInt(key));
            int actual = read(current, field);
            if (value == actual) continue;
            if (expected != null && (!expected.contains(key, net.minecraft.nbt.Tag.TAG_ANY_NUMERIC)
                    || expected.getInt(key) != actual)) {
                conflict = true;
                continue;
            }
            write(current, field, value);
            changed = true;
        }
        return new PatchResult(changed, conflict);
    }

    public static void storeTargetTag(CompoundTag config, String key, CompoundTag settings) {
        CompoundTag byTarget = config.getCompound(TARGETS);
        byTarget.put(key, settings);
        config.put(TARGETS, byTarget);
    }

    // ---- fault quarantine -------------------------------------------------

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

    public static void clearFaults(ItemStack stack) {
        CompoundTag state = state(stack);
        for (String key : java.util.Set.copyOf(state.getAllKeys())) {
            if (key.startsWith(QUARANTINE_PREFIX)) state.remove(key);
        }
        state.remove("locked");
        saveState(stack, state);
    }

    public static boolean blocked(ItemStack stack, String targetKey, long now) {
        return quarantine(stack, targetKey).blocked(now);
    }
}
