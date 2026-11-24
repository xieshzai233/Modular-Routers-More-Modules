package io.github.xieshzai233.routerlogistics.integration;

import net.minecraft.core.component.DataComponents;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.CustomData;

/** Central policy for operations that replace a module stack with a newly constructed stack. */
final class ModuleDataPolicy {
    private ModuleDataPolicy() {}

    static boolean resetAllowed(ItemStack stack) {
        if (!(stack.getItem() instanceof LogisticsModule || stack.getItem() instanceof FluidModule3
                || stack.getItem() instanceof ChemicalModuleOptions)) return true;
        var root = stack.getOrDefault(DataComponents.CUSTOM_DATA, CustomData.EMPTY).copyTag();
        for (String key : new String[]{SettingsStore.STATE, "routerlogistics_chemical_state"}) {
            var state = root.getCompound(key);
            if (hasProtectedState(state)) return false;
        }
        return true;
    }

    /** Tier conversion is permitted only from a pristine stack; never discard targets, filters, augments, or journals. */
    static boolean pristineForTierConversion(ItemStack stack) {
        if (!(stack.getItem() instanceof ChemicalModuleOptions) || stack.getCount() != 1) return false;
        var fresh = new ItemStack(stack.getItem());
        return ItemStack.isSameItemSameComponents(stack, fresh);
    }

    static boolean hasProtectedState(CompoundTag state) {
        var pending = state.getList(TransferJournal.KEY, net.minecraft.nbt.Tag.TAG_COMPOUND);
        var archived = state.getList(TransferJournal.ARCHIVE, net.minecraft.nbt.Tag.TAG_COMPOUND);
        if (!pending.isEmpty() || !archived.isEmpty()) return true;
        if (state.contains(FluidRemainder.RETURN_ONLY) || state.contains(FluidRemainder.LEGACY)) return true;
        // Disposable runtime keys. Several are no longer written since 0.5.0 (fair_cursor, fairness_signature,
        // allocation_fairness, timing_cooldown*, revision, pending, remaining_ticks) but stay listed so stacks
        // saved by older versions can still be reset. Journals are likewise only written by pre-0.5.0 builds
        // and remain protected. Any other key fails closed.
        for (String key : state.getAllKeys()) {
            if (!key.equals(TransferJournal.KEY) && !key.equals(TransferJournal.ARCHIVE)
                    && !key.equals("cursor") && !key.equals("fair_cursor") && !key.equals("chemical_slot_cursor")
                    && !key.equals("fairness_signature") && !key.equals("allocation_fairness") && !key.equals("timing_cooldown_until")
                    && !key.equals("timing_first_attempt") && !key.equals("timing_last_success") && !key.equals("timing_cooldown") && !key.equals("revision") && !key.equals("pending")
                    && !key.equals("remaining_ticks") && !key.startsWith("quarantine_")) return true;
        }
        return false;
    }
}
