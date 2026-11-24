package io.github.xieshzai233.routerlogistics.integration;

import com.mojang.brigadier.StringReader;
import com.mojang.brigadier.exceptions.CommandSyntaxException;
import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import io.github.xieshzai233.routerlogistics.RouterLogistics;
import java.util.Objects;
import me.desht.modularrouters.api.matching.IItemMatcher;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.component.DataComponentType;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.NbtOps;
import net.minecraft.nbt.NbtUtils;
import net.minecraft.nbt.Tag;
import net.minecraft.nbt.TagParser;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.StringRepresentable;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.registries.DeferredRegister;

public record ComponentRule(String item, String component, Mode mode, String value) {
    public static final int ID_LIMIT = 192, VALUE_LIMIT = 1024;
    private static final ResourceLocation CUSTOM_DATA = ResourceLocation.withDefaultNamespace("custom_data");
    private static final IItemMatcher NEVER = (stack, flags, access) -> false;

    public enum Mode implements StringRepresentable {
        EXISTS("exists"), EQUALS("equals"), CONTAINS("contains");
        private final String id;
        Mode(String id) { this.id = id; }
        @Override public String getSerializedName() { return id; }
    }

    private static final Codec<ComponentRule> CODEC = RecordCodecBuilder.create(b -> b.group(
            Codec.string(0, ID_LIMIT).optionalFieldOf("item", "").forGetter(ComponentRule::item),
            Codec.string(1, ID_LIMIT).fieldOf("component").forGetter(ComponentRule::component),
            StringRepresentable.fromEnum(Mode::values).fieldOf("mode").forGetter(ComponentRule::mode),
            Codec.string(0, VALUE_LIMIT).optionalFieldOf("value", "").forGetter(ComponentRule::value)
    ).apply(b, ComponentRule::new));

    static final StreamCodec<RegistryFriendlyByteBuf, ComponentRule> STREAM_CODEC = StreamCodec.composite(
            ByteBufCodecs.stringUtf8(ID_LIMIT), ComponentRule::item,
            ByteBufCodecs.stringUtf8(ID_LIMIT), ComponentRule::component,
            net.neoforged.neoforge.network.codec.NeoForgeStreamCodecs.enumCodec(Mode.class), ComponentRule::mode,
            ByteBufCodecs.stringUtf8(VALUE_LIMIT), ComponentRule::value, ComponentRule::new);

    private static final class Registration {
        private static final DeferredRegister.DataComponents TYPES = DeferredRegister.createDataComponents(
                Registries.DATA_COMPONENT_TYPE, RouterLogistics.ID);
        private static final java.util.function.Supplier<DataComponentType<ComponentRule>> RULE = TYPES.registerComponentType(
                "component_rule", b -> b.persistent(CODEC).networkSynchronized(STREAM_CODEC));
    }

    public static void register(IEventBus bus) { Registration.TYPES.register(bus); }
    public static ComponentRule read(ItemStack stack) { return stack.get(Registration.RULE.get()); }
    static void write(ItemStack stack, ComponentRule rule) { stack.set(Registration.RULE.get(), rule); }

    ComponentRule normalized() {
        return new ComponentRule(item.trim(), component.trim(), mode, mode == Mode.EXISTS ? "" : value.trim());
    }

    /** Both saving and the runtime matcher go through the same validation and typed decoding. */
    public String error(HolderLookup.Provider access) { return resolve(access).error(); }

    static IItemMatcher compile(ComponentRule rule) {
        if (rule == null) return NEVER;
        // MR supplies registry access when it tests a stack, not when it compiles the filter.
        // Cache the parsed, typed rule once per registry context (including null for non-value modes).
        return new IItemMatcher() {
            private HolderLookup.Provider context;
            private Resolved resolved;
            @Override public boolean matchItem(ItemStack stack, me.desht.modularrouters.api.matching.IModuleFlags flags,
                                               HolderLookup.Provider access) {
                if (resolved == null || context != access) {
                    context = access;
                    resolved = rule.resolve(access);
                }
                return resolved.matches(stack);
            }
        };
    }

    private Resolved resolve(HolderLookup.Provider access) {
        if (item.length() > ID_LIMIT || component.length() > ID_LIMIT || value.length() > VALUE_LIMIT) return bad("length");
        ResourceLocation itemId = item.isEmpty() ? null : ResourceLocation.tryParse(item);
        if (!item.isEmpty() && (itemId == null || !BuiltInRegistries.ITEM.containsKey(itemId))) return bad("item");
        Item target = itemId == null ? null : BuiltInRegistries.ITEM.get(itemId);
        ResourceLocation id = ResourceLocation.tryParse(component);
        if (id == null || !BuiltInRegistries.DATA_COMPONENT_TYPE.containsKey(id)) return bad("component");
        var type = BuiltInRegistries.DATA_COMPONENT_TYPE.get(id);
        if (mode == Mode.EXISTS) return new Resolved(target, type, mode, null, null);
        if (mode == Mode.CONTAINS && !CUSTOM_DATA.equals(id)) return bad("contains_type");
        try {
            Tag raw = parseValue(value);
            if (mode == Mode.CONTAINS) {
                if (!(raw instanceof CompoundTag fragment) || fragment.isEmpty()) return bad("fragment");
                return new Resolved(target, type, mode, fragment, null);
            }
            if (type.codec() == null) return bad("no_codec");
            // Registry-aware codecs can decode entries such as enchantments and item predicates.
            if (access == null) return bad("value");
            Object expected = type.codec().parse(access.createSerializationContext(NbtOps.INSTANCE), raw).result().orElse(null);
            return expected == null ? bad("value") : new Resolved(target, type, mode, expected, null);
        } catch (CommandSyntaxException | RuntimeException invalid) {
            return bad(mode == Mode.CONTAINS ? "fragment" : "value");
        }
    }

    static Tag parseValue(String text) throws CommandSyntaxException {
        if (text.length() > VALUE_LIMIT || !boundedDepth(text)) throw new IllegalArgumentException("SNBT limits exceeded");
        var reader = new StringReader(text);
        Tag value = new TagParser(reader).readValue();
        reader.skipWhitespace();
        if (reader.canRead()) throw new IllegalArgumentException("Trailing SNBT content");
        return value;
    }

    static boolean boundedDepth(String text) {
        int depth = 0;
        char quotation = 0;
        boolean escaped = false;
        for (int i = 0; i < text.length(); i++) {
            char c = text.charAt(i);
            if (quotation != 0) {
                if (escaped) escaped = false;
                else if (c == '\\') escaped = true;
                else if (c == quotation) quotation = 0;
            } else if (c == '\'' || c == '"') quotation = c;
            else if (c == '[' || c == '{') { if (++depth > 32) return false; }
            else if (c == ']' || c == '}') { if (--depth < 0) return false; }
        }
        return depth == 0 && quotation == 0;
    }

    static boolean contains(CompoundTag pattern, CompoundTag actual) {
        return !pattern.isEmpty() && NbtUtils.compareNbt(pattern, actual, true);
    }

    private static Resolved bad(String error) { return new Resolved(null, null, null, null, error); }

    private record Resolved(Item item, DataComponentType<?> type, Mode mode, Object expected, String error) {
        boolean matches(ItemStack stack) {
            if (error != null || stack.isEmpty() || item != null && !stack.is(item) || !stack.has(type)) return false;
            return switch (mode) {
                case EXISTS -> true;
                case EQUALS -> Objects.equals(expected, stack.get(type));
                case CONTAINS -> {
                    var data = stack.get(DataComponents.CUSTOM_DATA);
                    yield data != null && data.matchedBy((CompoundTag) expected);
                }
            };
        }
    }
}
