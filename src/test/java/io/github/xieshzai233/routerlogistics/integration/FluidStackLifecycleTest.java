package io.github.xieshzai233.routerlogistics.integration;

import static org.junit.jupiter.api.Assertions.*;

import net.minecraft.SharedConstants;
import net.minecraft.core.RegistryAccess;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.Bootstrap;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.component.CustomData;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

/** Uses vanilla item stacks, real component copying and the NBT codec, not CompoundTag.copy alone. */
class FluidStackLifecycleTest {
    @BeforeAll static void bootstrap() {
        SharedConstants.tryDetectVersion();
        Bootstrap.bootStrap();
    }

    @Test void splittingAnOldStackCannotMakeEitherLegacyCopySpendable() {
        var stack = new ItemStack(Items.PAPER, 2);
        var state = new CompoundTag();
        state.put(FluidRemainder.LEGACY, water(150));
        SettingsStore.saveState(stack, state);
        var split = stack.split(1);
        assertEquals(1, stack.getCount());
        assertEquals(1, split.getCount());
        for (var fragment : new ItemStack[]{stack, split}) {
            var persisted = roundTrip(fragment);
            var restored = SettingsStore.state(persisted);
            assertEquals(150, restored.getCompound(FluidRemainder.LEGACY).getInt("amount"));
            assertFalse(FluidRemainder.canReturn(persisted.getCount(), persisted.getMaxStackSize(), restored));
        }
    }

    @Test void returnOnlyBalanceKeepsItsSingleItemLimitAcrossSaveAndReload() {
        var stack = new ItemStack(Items.PAPER);
        stack.set(DataComponents.MAX_STACK_SIZE, 1);
        var state = new CompoundTag();
        FluidRemainder.store(state, water(30));
        SettingsStore.saveState(stack, state);
        var restored = roundTrip(stack);
        assertEquals(1, restored.getMaxStackSize());
        assertEquals(1, restored.getCount());
        assertFalse(restored.isStackable());
        assertTrue(FluidRemainder.canReturn(restored.getCount(), restored.getMaxStackSize(), SettingsStore.state(restored)));
        assertEquals(30, SettingsStore.state(restored).getCompound(FluidRemainder.RETURN_ONLY).getInt("amount"));
    }

    private static ItemStack roundTrip(ItemStack stack) {
        var lookup = RegistryAccess.fromRegistryOfRegistries(BuiltInRegistries.REGISTRY);
        return ItemStack.parseOptional(lookup, (CompoundTag) stack.save(lookup));
    }

    private static CompoundTag water(int amount) {
        var tag = new CompoundTag();
        tag.putString("id", "minecraft:water");
        tag.putInt("amount", amount);
        return tag;
    }
}
