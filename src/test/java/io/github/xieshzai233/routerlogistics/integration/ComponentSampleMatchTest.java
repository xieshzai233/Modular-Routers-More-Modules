package io.github.xieshzai233.routerlogistics.integration;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.mojang.serialization.Codec;
import java.util.Map;
import java.util.Set;
import net.minecraft.core.component.DataComponentType;
import org.junit.jupiter.api.Test;

/** Exercises the exact-sample comparison rules without booting NeoForge or the item registry. */
class ComponentSampleMatchTest {
    private static final DataComponentType<Integer> DAMAGE = component(Codec.INT);
    private static final DataComponentType<String> NAME = component(Codec.STRING);
    private static final DataComponentType<String> ENCHANT = component(Codec.STRING);

    /** Plain component types: the comparison never needs a registry, so tests stay loader-free. */
    private static <T> DataComponentType<T> component(Codec<T> codec) {
        return DataComponentType.<T>builder().persistent(codec).build();
    }

    private record Item(String id, int damage, Map<DataComponentType<?>, Object> patched) {
        Item(String id) { this(id, 0, Map.of()); }
        Item with(DataComponentType<?> type, Object value) {
            var copy = new java.util.LinkedHashMap<>(patched);
            copy.put(type, value);
            return new Item(id, damage, copy);
        }
        Item damaged(int newDamage) { return new Item(id, newDamage, patched); }
    }

    private static final ComponentSampleMatch.SampleAccess<Item> ACCESS = new ComponentSampleMatch.SampleAccess<Item>() {
        @Override public boolean sameItem(Item sample, Item target) { return sample.id().equals(target.id()); }
        @Override public int damage(Item item) { return item.damage(); }
        @Override public Set<DataComponentType<?>> patchedKeys(Item item) { return item.patched().keySet(); }
        @Override public Object component(Item item, DataComponentType<?> type) { return item.patched().get(type); }
    };

    private static boolean match(Item sample, Item target, boolean durability, boolean components,
                                 ComponentSampleMatch.NbtMode mode) {
        return ComponentSampleMatch.matchCore(ACCESS, sample, target, durability, components, mode,
                type -> !durability && type == DAMAGE);
    }

    @Test void differentItemsNeverMatch() {
        var sample = new Item("minecraft:stick");
        assertFalse(match(sample, new Item("minecraft:stone"), false, true, ComponentSampleMatch.NbtMode.ALL));
        assertFalse(match(sample, new Item("minecraft:stone"), false, false, ComponentSampleMatch.NbtMode.ALL));
    }

    @Test void componentMatchingOffComparesOnlyTheItem() {
        var sample = new Item("minecraft:sword").with(NAME, "Sharp").with(ENCHANT, "sharpness");
        var target = new Item("minecraft:sword").with(NAME, "Dull").damaged(3);
        assertTrue(match(sample, target, false, false, ComponentSampleMatch.NbtMode.ALL));
        assertTrue(match(sample, target, false, false, ComponentSampleMatch.NbtMode.ANY));
    }

    @Test void durabilityOnlyIgnoresOtherComponents() {
        var sample = new Item("minecraft:sword").with(NAME, "Sharp").damaged(2);
        var sameWear = new Item("minecraft:sword").with(NAME, "Other").damaged(2);
        var otherWear = new Item("minecraft:sword").with(NAME, "Sharp").damaged(5);
        assertTrue(match(sample, sameWear, true, false, ComponentSampleMatch.NbtMode.ALL));
        assertFalse(match(sample, otherWear, true, false, ComponentSampleMatch.NbtMode.ALL));
    }

    /** Regression: with durability matching off, a different damage value must not break component matching. */
    @Test void damageDoesNotDecideWhenDurabilityMatchingIsOff() {
        var sample = new Item("minecraft:sword").with(ENCHANT, "sharpness").damaged(1);
        var worn = new Item("minecraft:sword").with(ENCHANT, "sharpness").damaged(9);
        assertTrue(match(sample, worn, false, true, ComponentSampleMatch.NbtMode.ALL));
        assertTrue(match(sample, worn, false, true, ComponentSampleMatch.NbtMode.ANY));
    }

    /** The mirrored case: equal damage alone must not satisfy the OR mode. */
    @Test void anyModeDoesNotMatchOnDamageAlone() {
        var sample = new Item("minecraft:sword").with(ENCHANT, "sharpness").damaged(4);
        var onlySameWear = new Item("minecraft:sword").with(ENCHANT, "smite").damaged(4);
        assertFalse(match(sample, onlySameWear, false, true, ComponentSampleMatch.NbtMode.ANY));
    }

    @Test void allModeRequiresEveryComponent() {
        var sample = new Item("minecraft:book").with(NAME, "Tome").with(ENCHANT, "mending");
        assertTrue(match(sample, new Item("minecraft:book").with(NAME, "Tome").with(ENCHANT, "mending"),
                false, true, ComponentSampleMatch.NbtMode.ALL));
        assertFalse(match(sample, new Item("minecraft:book").with(NAME, "Tome").with(ENCHANT, "unbreaking"),
                false, true, ComponentSampleMatch.NbtMode.ALL));
        assertFalse(match(sample, new Item("minecraft:book").with(NAME, "Tome"),
                false, true, ComponentSampleMatch.NbtMode.ALL));
    }

    @Test void anyModeNeedsOneMatch() {
        var sample = new Item("minecraft:book").with(NAME, "Tome").with(ENCHANT, "mending");
        assertTrue(match(sample, new Item("minecraft:book").with(NAME, "Other").with(ENCHANT, "mending"),
                false, true, ComponentSampleMatch.NbtMode.ANY));
        assertFalse(match(sample, new Item("minecraft:book").with(NAME, "Other").with(ENCHANT, "other"),
                false, true, ComponentSampleMatch.NbtMode.ANY));
    }

    @Test void sampleWithoutComponentsAcceptsBothModes() {
        var sample = new Item("minecraft:stick");
        var target = new Item("minecraft:stick").with(NAME, "Named");
        assertTrue(match(sample, target, false, true, ComponentSampleMatch.NbtMode.ALL));
        assertTrue(match(sample, target, false, true, ComponentSampleMatch.NbtMode.ANY));
    }

    @Test void durabilityAloneStillAppliesInEitherMode() {
        var sample = new Item("minecraft:pickaxe").damaged(7);
        assertTrue(match(sample, new Item("minecraft:pickaxe").damaged(7), true, true, ComponentSampleMatch.NbtMode.ALL));
        assertFalse(match(sample, new Item("minecraft:pickaxe").damaged(8), true, true, ComponentSampleMatch.NbtMode.ANY));
    }
}
