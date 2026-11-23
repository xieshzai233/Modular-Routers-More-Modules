package io.github.xieshzai233.routerlogistics.integration;

import static org.junit.jupiter.api.Assertions.*;

import net.minecraft.nbt.CompoundTag;
import org.junit.jupiter.api.Test;

class FluidRemainderTest {
    @Test void legacyCopiesNeverBecomeSpendableEvenIfAlreadySplit() {
        var legacy = new CompoundTag();
        legacy.put(FluidRemainder.LEGACY, water(150));
        assertFalse(FluidRemainder.canRun(2));
        for (var fragment : new CompoundTag[]{legacy.copy(), legacy.copy()}) {
            assertFalse(FluidRemainder.canReturn(1, 64, fragment));
            assertFalse(FluidRemainder.canReturn(1, 1, fragment));
            assertEquals(150, fragment.getCompound(FluidRemainder.LEGACY).getInt("amount"));
        }
    }

    @Test void newRemainderRequiresAStackLockedToOneAndClearsWithoutTouchingLegacy() {
        var state = new CompoundTag();
        state.put(FluidRemainder.LEGACY, water(150));
        FluidRemainder.store(state, water(30));
        assertFalse(FluidRemainder.canReturn(2, 1, state));
        assertFalse(FluidRemainder.canReturn(1, 64, state));
        var restored = state.copy();
        assertTrue(FluidRemainder.canReturn(1, 1, restored));
        assertEquals(30, restored.getCompound(FluidRemainder.RETURN_ONLY).getInt("amount"));
        FluidRemainder.store(restored, new CompoundTag());
        assertFalse(FluidRemainder.canReturn(1, 1, restored));
        assertEquals(150, restored.getCompound(FluidRemainder.LEGACY).getInt("amount"));
    }

    private static CompoundTag water(int amount) {
        var tag = new CompoundTag();
        tag.putString("id", "minecraft:water");
        tag.putInt("amount", amount);
        return tag;
    }
}
