package io.github.xieshzai233.routerlogistics.integration;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.Tag;

/** Keep legacy balances as evidence: any old stack may be a fragment of a prior split. */
final class FluidRemainder {
    static final String LEGACY = "held_fluid";
    static final String RETURN_ONLY = "fluid_to_return";

    private FluidRemainder() {}

    static boolean canRun(int count) {
        return count == 1;
    }

    static boolean canReturn(int count, int maxStackSize, CompoundTag state) {
        return canRun(count) && maxStackSize == 1 && state.contains(RETURN_ONLY);
    }

    static void store(CompoundTag state, Tag remainder) {
        if (remainder instanceof CompoundTag compound && compound.isEmpty()) state.remove(RETURN_ONLY);
        else state.put(RETURN_ONLY, remainder.copy());
    }
}
