package io.github.xieshzai233.routerlogistics.integration;

import static io.github.xieshzai233.routerlogistics.integration.ComponentSampleMatch.NbtMode.ALL;
import static io.github.xieshzai233.routerlogistics.integration.ComponentSampleMatch.NbtMode.ANY;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Set;
import org.junit.jupiter.api.Test;

/**
 * Exercises the exact-sample comparison rules without booting NeoForge, the item registry or component types:
 * the comparison key is just a name, which is all the rules need.
 */
class ComponentSampleMatchTest {
    private static final String DAMAGE = "minecraft:damage", NAME = "minecraft:custom_name", ENCHANT = "minecraft:enchantments";

    private record Item(String id, int damage, Map<String, Object> patched) {
        Item(String id) { this(id, 0, Map.of()); }

        Item with(String key, Object value) {
            Map<String, Object> copy = new LinkedHashMap<>(patched);
            copy.put(key, value);
            return new Item(id, damage, copy);
        }

        Item worn(int newDamage) { return new Item(id, newDamage, patched).with(DAMAGE, newDamage); }
    }

    private static final ComponentSampleMatch.SampleAccess<Item, String> ACCESS =
            new ComponentSampleMatch.SampleAccess<Item, String>() {
                @Override public boolean sameItem(Item sample, Item target) { return sample.id().equals(target.id()); }
                @Override public int damage(Item item) { return item.damage(); }
                @Override public Set<String> patchedKeys(Item item) { return item.patched().keySet(); }
                @Override public Object component(Item item, String key) { return item.patched().get(key); }
            };

    private static boolean match(Item sample, Item target, boolean durability, boolean components,
                                 ComponentSampleMatch.NbtMode mode) {
        return ComponentSampleMatch.compileCore(ACCESS, sample, durability, components, mode, DAMAGE).test(target);
    }

    @Test void differentItemsNeverMatch() {
        var sample = new Item("minecraft:stick");
        var stone = new Item("minecraft:stone");
        assertFalse(match(sample, stone, false, true, ALL));
        assertFalse(match(sample, stone, false, false, ALL));
    }

    @Test void componentMatchingOffComparesOnlyTheItem() {
        var sample = new Item("minecraft:sword").with(NAME, "Sharp").with(ENCHANT, "sharpness");
        var target = new Item("minecraft:sword").with(NAME, "Dull").worn(3);
        assertTrue(match(sample, target, false, false, ALL));
        assertTrue(match(sample, target, false, false, ANY));
    }

    @Test void durabilityOnlyIgnoresOtherComponents() {
        var sample = new Item("minecraft:sword").with(NAME, "Sharp").worn(2);
        var sameWear = new Item("minecraft:sword").with(NAME, "Other").worn(2);
        var otherWear = new Item("minecraft:sword").with(NAME, "Sharp").worn(5);
        assertTrue(match(sample, sameWear, true, false, ALL));
        assertFalse(match(sample, otherWear, true, false, ALL));
    }

    /** Regression: with durability matching off, a different damage value must not break component matching. */
    @Test void damageDoesNotDecideWhenDurabilityMatchingIsOff() {
        var sample = new Item("minecraft:sword").with(ENCHANT, "sharpness").worn(1);
        var worn = new Item("minecraft:sword").with(ENCHANT, "sharpness").worn(9);
        assertTrue(match(sample, worn, false, true, ALL));
        assertTrue(match(sample, worn, false, true, ANY));
    }

    /** The mirrored case: equal damage alone must not satisfy the OR mode. */
    @Test void anyModeDoesNotMatchOnDamageAlone() {
        var sample = new Item("minecraft:sword").with(ENCHANT, "sharpness").worn(4);
        var onlySameWear = new Item("minecraft:sword").with(ENCHANT, "smite").worn(4);
        assertFalse(match(sample, onlySameWear, false, true, ANY));
    }

    @Test void matchingDamageCannotBypassOtherComponentsInAnyMode() {
        var sample = new Item("sword").with(ENCHANT, "sharpness").worn(4);
        var compiled = ComponentSampleMatch.compileCore(ACCESS, sample, true, true, ANY, DAMAGE);
        assertFalse(compiled.test(new Item("sword").with(ENCHANT, "smite").worn(4)));
        assertTrue(compiled.test(sample));
        assertFalse(compiled.test(sample.worn(5)));
    }

    @Test void damageOnlyPatchLeavesNoComponentConstraint() {
        var sample = new Item("sword").worn(4);
        assertTrue(match(sample, sample.worn(5), false, true, ANY));
        assertTrue(match(sample, sample, true, true, ANY));
        assertFalse(match(sample, sample.worn(5), true, true, ANY));
    }

    @Test void allModeRequiresEveryComponent() {
        var sample = new Item("minecraft:book").with(NAME, "Tome").with(ENCHANT, "mending");
        assertTrue(match(sample, new Item("minecraft:book").with(NAME, "Tome").with(ENCHANT, "mending"),
                false, true, ALL));
        assertFalse(match(sample, new Item("minecraft:book").with(NAME, "Tome").with(ENCHANT, "unbreaking"),
                false, true, ALL));
        assertFalse(match(sample, new Item("minecraft:book").with(NAME, "Tome"), false, true, ALL));
    }

    @Test void anyModeNeedsOneMatch() {
        var sample = new Item("minecraft:book").with(NAME, "Tome").with(ENCHANT, "mending");
        assertTrue(match(sample, new Item("minecraft:book").with(NAME, "Other").with(ENCHANT, "mending"),
                false, true, ANY));
        assertFalse(match(sample, new Item("minecraft:book").with(NAME, "Other").with(ENCHANT, "other"),
                false, true, ANY));
    }

    @Test void sampleWithoutComponentsAcceptsBothModes() {
        var sample = new Item("minecraft:stick");
        var target = new Item("minecraft:stick").with(NAME, "Named");
        assertTrue(match(sample, target, false, true, ALL));
        assertTrue(match(sample, target, false, true, ANY));
    }

    @Test void durabilityAloneStillAppliesInEitherMode() {
        var sample = new Item("minecraft:pickaxe").worn(7);
        assertTrue(match(sample, new Item("minecraft:pickaxe").worn(7), true, true, ALL));
        assertFalse(match(sample, new Item("minecraft:pickaxe").worn(8), true, true, ANY));
    }
}
