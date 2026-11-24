package io.github.xieshzai233.routerlogistics.integration;

import net.minecraft.SharedConstants;
import net.minecraft.core.RegistryAccess;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.TagParser;
import net.minecraft.network.chat.Component;
import net.minecraft.server.Bootstrap;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.component.CustomData;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import static io.github.xieshzai233.routerlogistics.integration.ComponentRule.Mode.*;
import static org.junit.jupiter.api.Assertions.*;

class ComponentRuleTest {
    private static RegistryAccess access;

    @BeforeAll static void bootstrap() {
        SharedConstants.tryDetectVersion();
        Bootstrap.bootStrap();
        access = RegistryAccess.fromRegistryOfRegistries(BuiltInRegistries.REGISTRY);
    }

    @Test void existsTestsEffectiveComponentsAndOptionalItemLimit() {
        var named = new ItemStack(Items.STICK);
        var rule = new ComponentRule("minecraft:stick", "minecraft:custom_name", EXISTS, "");
        assertFalse(matches(rule, named));
        named.set(DataComponents.CUSTOM_NAME, Component.literal("one"));
        assertTrue(matches(rule, named));
        assertFalse(matches(new ComponentRule("minecraft:stone", "minecraft:custom_name", EXISTS, ""), named));
        assertFalse(matches(null, named));
    }

    @Test void equalsComparesOnlyTheTypedSelectedComponent() {
        var sword = new ItemStack(Items.IRON_SWORD);
        sword.set(DataComponents.DAMAGE, 4);
        sword.set(DataComponents.CUSTOM_NAME, Component.literal("Different name"));
        var rule = new ComponentRule("", "minecraft:damage", EQUALS, "4");
        assertTrue(matches(rule, sword));
        sword.set(DataComponents.DAMAGE, 5);
        assertFalse(matches(rule, sword));
        assertFalse(matches(rule, new ItemStack(Items.STICK)));
    }

    @Test void containsIsStructuredAndIgnoresExtraKeysWithoutMutatingCandidate() throws Exception {
        var stack = new ItemStack(Items.PAPER);
        var rule = new ComponentRule("", "minecraft:custom_data", CONTAINS, "{meta:{rarity:'epic'}}");
        CompoundTag extra = TagParser.parseTag("{meta:{rarity:'epic',quality:2},owner:'Alex'}");
        stack.set(DataComponents.CUSTOM_DATA, CustomData.of(extra));
        assertTrue(matches(rule, stack));
        assertEquals(extra, stack.get(DataComponents.CUSTOM_DATA).copyTag());
        stack.set(DataComponents.CUSTOM_DATA, CustomData.of(TagParser.parseTag("{meta:{quality:2}}")));
        assertFalse(matches(rule, stack));
        stack.set(DataComponents.CUSTOM_DATA, CustomData.of(TagParser.parseTag("{meta:{rarity:'rare'}}")));
        assertFalse(matches(rule, stack));
    }

    @Test void rejectsInvalidModesAndValuesBeforeSave() {
        assertEquals("component", new ComponentRule("", "example:missing", EXISTS, "").error(access));
        assertEquals("item", new ComponentRule("example:missing", "minecraft:custom_data", EXISTS, "").error(access));
        assertEquals("contains_type", new ComponentRule("", "minecraft:damage", CONTAINS, "{x:1}").error(access));
        assertEquals("fragment", new ComponentRule("", "minecraft:custom_data", CONTAINS, "{}").error(access));
        assertEquals("fragment", new ComponentRule("", "minecraft:custom_data", CONTAINS, "{a:1} junk").error(access));
        assertEquals("value", new ComponentRule("", "minecraft:damage", EQUALS, "'not a number'").error(access));
        assertEquals("length", new ComponentRule("", "minecraft:damage", EQUALS, "a".repeat(1025)).error(access));
        assertFalse(ComponentRule.boundedDepth("[".repeat(33) + "]".repeat(33)));
    }

    private static boolean matches(ComponentRule rule, ItemStack stack) {
        return ComponentRule.compile(rule).matchItem(stack, null, access);
    }
}
