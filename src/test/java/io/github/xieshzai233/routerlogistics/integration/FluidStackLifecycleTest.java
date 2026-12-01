package io.github.xieshzai233.routerlogistics.integration;

import static org.junit.jupiter.api.Assertions.*;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.NbtAccounter;
import net.minecraft.nbt.NbtIo;
import org.junit.jupiter.api.Test;

/** Exercises binary persistence of the remainder state. Real inventory operations require a loaded game. */
class FluidStackLifecycleTest {
    @Test void legacyStateRemainsEvidenceAfterBinaryReload() throws IOException {
        var state = new CompoundTag();
        state.put(FluidRemainder.LEGACY, water(150));
        for (int maxStackSize : new int[]{1, 64}) {
            var fragment = roundTrip(state);
            assertEquals(150, fragment.getCompound(FluidRemainder.LEGACY).getInt("amount"));
            assertFalse(FluidRemainder.canReturn(1, maxStackSize, fragment));
        }
    }

    @Test void returnOnlyBalanceSurvivesBinaryReloadButRequiresSingleItemLimit() throws IOException {
        var state = new CompoundTag();
        FluidRemainder.store(state, water(30));
        var restored = roundTrip(state);
        assertEquals(30, FluidRemainder.storedAmount(restored.getCompound(FluidRemainder.RETURN_ONLY)));
        assertTrue(FluidRemainder.canReturn(1, 1, restored));
        assertFalse(FluidRemainder.canReturn(2, 1, restored));
        assertFalse(FluidRemainder.canReturn(1, 64, restored));
    }

    @Test void storedAmountReadsBothCodecAndLegacyKeys() {
        var codecStyle = water(1_000);
        codecStyle.putLong("Amount", 1_000);
        assertEquals(1_000, FluidRemainder.storedAmount(codecStyle));
        assertEquals(250, FluidRemainder.storedAmount(water(250)));
        var both = water(250);
        both.putLong("Amount", 1_000);
        assertEquals(1_000, FluidRemainder.storedAmount(both));
    }

    private static CompoundTag roundTrip(CompoundTag state) throws IOException {
        var bytes = new ByteArrayOutputStream();
        NbtIo.writeCompressed(state, bytes);
        return NbtIo.readCompressed(new ByteArrayInputStream(bytes.toByteArray()), NbtAccounter.unlimitedHeap());
    }

    private static CompoundTag water(int amount) {
        var tag = new CompoundTag();
        tag.putString("id", "minecraft:water");
        tag.putInt("amount", amount);
        return tag;
    }
}
