package io.github.xieshzai233.routerlogistics.integration;

import com.mojang.serialization.Codec;
import java.util.Map;
import java.util.Set;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.NbtOps;
import net.minecraft.nbt.NbtUtils;
import net.minecraft.nbt.TagParser;
import org.junit.jupiter.api.Test;
import static io.github.xieshzai233.routerlogistics.integration.ComponentRule.Mode.*;
import static org.junit.jupiter.api.Assertions.*;

/** Use the production resolution and comparison logic without booting NeoForge's mod loader. */
class ComponentRuleTest {
    private static final String NAME = "minecraft:custom_name", DAMAGE = "minecraft:damage", DATA = "minecraft:custom_data";
    private static final String STICK = "minecraft:stick", STONE = "minecraft:stone";
    private static final Set<String> ITEMS = Set.of(STICK, STONE), COMPONENTS = Set.of(NAME, DAMAGE, DATA);

    @Test void existsTestsComponentsAndOptionalItemLimit() {
        var named = new Stack(STICK, Map.of(NAME, "one"));
        var rule = new ComponentRule(STICK, NAME, EXISTS, "");
        assertFalse(matches(rule, new Stack(STICK, Map.of())));
        assertTrue(matches(rule, named));
        assertFalse(matches(new ComponentRule(STONE, NAME, EXISTS, ""), named));
        assertTrue(matches(new ComponentRule("", NAME, EXISTS, ""), named));
    }

    @Test void equalsComparesOnlyTheTypedSelectedComponent() {
        var rule = new ComponentRule("", DAMAGE, EQUALS, "4");
        assertTrue(matches(rule, new Stack(STICK, Map.of(DAMAGE, 4, NAME, "ignored"))));
        assertFalse(matches(rule, new Stack(STICK, Map.of(DAMAGE, 5))));
        assertFalse(matches(rule, new Stack(STICK, Map.of())));
    }

    @Test void containsIsStructuredAndIgnoresExtraKeysWithoutMutatingCandidate() throws Exception {
        var rule = new ComponentRule("", DATA, CONTAINS, "{meta:{rarity:'epic'}}");
        CompoundTag extra = TagParser.parseTag("{meta:{rarity:'epic',quality:2},owner:'Alex'}");
        var before = extra.copy();
        assertTrue(matches(rule, new Stack(STICK, Map.of(DATA, extra))));
        assertEquals(before, extra);
        assertFalse(matches(rule, new Stack(STICK, Map.of(DATA, TagParser.parseTag("{meta:{quality:2}}")))));
        assertFalse(matches(rule, new Stack(STICK, Map.of(DATA, TagParser.parseTag("{meta:{rarity:'rare'}}")))));
    }

    @Test void selectedCustomDataFieldsMustBothMatchButUnselectedFieldsDoNotMatter() throws Exception {
        var rule = new ComponentRule("", DATA, CONTAINS, "{grade:3,owner:'Alex'}");
        assertTrue(matches(rule, new Stack(STONE, Map.of(DATA, TagParser.parseTag("{grade:3,owner:'Alex',note:'ignored'}")))));
        assertFalse(matches(rule, new Stack(STONE, Map.of(DATA, TagParser.parseTag("{grade:3}")))));
        assertFalse(matches(rule, new Stack(STONE, Map.of(DATA, TagParser.parseTag("{grade:3,owner:'Steve'}")))));
    }

    @Test void rejectsInvalidModesAndValuesBeforeSave() {
        assertEquals("component", resolve(new ComponentRule("", "example:missing", EXISTS, "")).error());
        assertEquals("item", resolve(new ComponentRule("example:missing", DATA, EXISTS, "")).error());
        assertEquals("contains_type", resolve(new ComponentRule("", DAMAGE, CONTAINS, "{x:1}")).error());
        assertEquals("fragment", resolve(new ComponentRule("", DATA, CONTAINS, "{}")).error());
        assertEquals("fragment", resolve(new ComponentRule("", DATA, CONTAINS, "{a:1} junk")).error());
        assertEquals("value", resolve(new ComponentRule("", DAMAGE, EQUALS, "'not a number'")).error());
        assertEquals("length", resolve(new ComponentRule("", DAMAGE, EQUALS, "a".repeat(1025))).error());
        assertFalse(ComponentRule.boundedDepth("[".repeat(33) + "]".repeat(33)));
    }

    @Test void ruleRoundTripsThroughItsPersistenceCodec() {
        var rule = new ComponentRule(STICK, DATA, CONTAINS, "{id:'x'}");
        var encoded = ComponentRule.CODEC.encodeStart(NbtOps.INSTANCE, rule).getOrThrow();
        assertEquals(rule, ComponentRule.CODEC.parse(NbtOps.INSTANCE, encoded).getOrThrow());
    }

    private static ComponentRule.Resolved<String, String> resolve(ComponentRule rule) {
        return rule.resolve(id -> ITEMS.contains(id.toString()) ? id.toString() : null,
                id -> COMPONENTS.contains(id.toString()) ? id.toString() : null,
                type -> type.equals(DAMAGE) ? Codec.INT : null, NbtOps.INSTANCE);
    }

    private static boolean matches(ComponentRule rule, Stack stack) { return resolve(rule).matches(stack, CANDIDATE); }

    private record Stack(String item, Map<String, Object> components) {}

    private static final ComponentRule.Candidate<Stack, String, String> CANDIDATE = new ComponentRule.Candidate<>() {
        @Override public boolean isItem(Stack stack, String item) { return stack.item().equals(item); }
        @Override public boolean has(Stack stack, String type) { return stack.components().containsKey(type); }
        @Override public Object value(Stack stack, String type) { return stack.components().get(type); }
        @Override public boolean contains(Stack stack, CompoundTag fragment) {
            return NbtUtils.compareNbt(fragment, (CompoundTag) stack.components().get(DATA), true);
        }
    };
}
