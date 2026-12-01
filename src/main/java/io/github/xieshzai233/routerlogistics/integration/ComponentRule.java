package io.github.xieshzai233.routerlogistics.integration;

import com.mojang.brigadier.StringReader;
import com.mojang.brigadier.exceptions.CommandSyntaxException;
import com.mojang.serialization.Codec;
import com.mojang.serialization.DynamicOps;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import io.github.xieshzai233.routerlogistics.RouterLogistics;
import java.util.Objects;
import java.util.function.Function;
import me.desht.modularrouters.api.matching.IItemMatcher;
import me.desht.modularrouters.api.matching.IModuleFlags;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.component.DataComponentType;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.NbtOps;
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
import net.neoforged.neoforge.network.codec.NeoForgeStreamCodecs;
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

    static final Codec<ComponentRule> CODEC = RecordCodecBuilder.create(b -> b.group(
            Codec.string(0, ID_LIMIT).optionalFieldOf("item", "").forGetter(ComponentRule::item),
            Codec.string(1, ID_LIMIT).fieldOf("component").forGetter(ComponentRule::component),
            StringRepresentable.fromEnum(Mode::values).fieldOf("mode").forGetter(ComponentRule::mode),
            Codec.string(0, VALUE_LIMIT).optionalFieldOf("value", "").forGetter(ComponentRule::value)
    ).apply(b, ComponentRule::new));

    static final StreamCodec<RegistryFriendlyByteBuf, ComponentRule> STREAM_CODEC = StreamCodec.composite(
            ByteBufCodecs.stringUtf8(ID_LIMIT), ComponentRule::item,
            ByteBufCodecs.stringUtf8(ID_LIMIT), ComponentRule::component,
            NeoForgeStreamCodecs.enumCodec(Mode.class), ComponentRule::mode,
            ByteBufCodecs.stringUtf8(VALUE_LIMIT), ComponentRule::value, ComponentRule::new);

    private static final class Registration {
        private static final DeferredRegister.DataComponents TYPES = DeferredRegister.createDataComponents(
                Registries.DATA_COMPONENT_TYPE, RouterLogistics.ID);
        private static final java.util.function.Supplier<DataComponentType<ComponentRule>> RULE = TYPES.registerComponentType(
                "component_rule", b -> b.persistent(CODEC).networkSynchronized(STREAM_CODEC));
    }

    public static void register(IEventBus bus) { RouterLogistics.registerWithLegacyAliases(Registration.TYPES, bus); }
    public static ComponentRule read(ItemStack stack) { return stack.get(Registration.RULE.get()); }
    static void write(ItemStack stack, ComponentRule rule) { stack.set(Registration.RULE.get(), rule); }
    /** Exact-sample mode and rule mode are mutually exclusive; saving one clears the other. */
    static void clear(ItemStack stack) { stack.remove(Registration.RULE.get()); }

    ComponentRule normalized() {
        return new ComponentRule(item.trim(), component.trim(), mode, mode == Mode.EXISTS ? "" : value.trim());
    }

    String error(HolderLookup.Provider access) { return resolve(access).error(); }

    static IItemMatcher compile(ComponentRule rule) {
        if (rule == null) return NEVER;
        // Modular Routers supplies registry access at match time. Parse only on the first match for that context.
        return new IItemMatcher() {
            private HolderLookup.Provider context;
            private Resolved<Item, DataComponentType<?>> resolved;
            @Override public boolean matchItem(ItemStack stack, IModuleFlags flags, HolderLookup.Provider access) {
                if (stack.isEmpty()) return false;
                if (resolved == null || context != access) {
                    resolved = rule.resolve(access);
                    context = access;
                }
                return resolved.matches(stack, StackAccess.INSTANCE);
            }
        };
    }

    private Resolved<Item, DataComponentType<?>> resolve(HolderLookup.Provider access) {
        return resolve(id -> BuiltInRegistries.ITEM.getOptional(id).orElse(null),
                id -> BuiltInRegistries.DATA_COMPONENT_TYPE.getOptional(id).orElse(null), DataComponentType::codec,
                access == null ? null : access.createSerializationContext(NbtOps.INSTANCE));
    }

    /** Same decoding path for persisted rules, new edits and matcher compilation. */
    <I, C> Resolved<I, C> resolve(Function<ResourceLocation, I> findItem, Function<ResourceLocation, C> findComponent,
                                Function<C, Codec<?>> codec, DynamicOps<Tag> ops) {
        if (item.length() > ID_LIMIT || component.length() > ID_LIMIT || value.length() > VALUE_LIMIT) return bad("length");
        ResourceLocation itemId = item.isEmpty() ? null : ResourceLocation.tryParse(item);
        I target = itemId == null ? null : findItem.apply(itemId);
        if (!item.isEmpty() && target == null) return bad("item");
        ResourceLocation id = ResourceLocation.tryParse(component);
        C type = id == null ? null : findComponent.apply(id);
        if (type == null) return bad("component");
        if (mode == Mode.EXISTS) return new Resolved<>(target, type, mode, null, null);
        if (mode == Mode.CONTAINS && !CUSTOM_DATA.equals(id)) return bad("contains_type");
        try {
            Tag raw = parseValue(value);
            if (mode == Mode.CONTAINS) {
                if (!(raw instanceof CompoundTag fragment) || fragment.isEmpty()) return bad("fragment");
                return new Resolved<>(target, type, mode, fragment, null);
            }
            var parser = codec.apply(type);
            if (parser == null) return bad("no_codec");
            if (ops == null) return bad("value");
            Object expected = parser.parse(ops, raw).result().orElse(null);
            return expected == null ? bad("value") : new Resolved<>(target, type, mode, expected, null);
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

    private static <I, C> Resolved<I, C> bad(String error) { return new Resolved<>(null, null, null, null, error); }

    interface Candidate<S, I, C> {
        boolean isItem(S stack, I item);
        boolean has(S stack, C type);
        Object value(S stack, C type);
        boolean contains(S stack, CompoundTag fragment);
    }

    record Resolved<I, C>(I item, C type, Mode mode, Object expected, String error) {
        <S> boolean matches(S stack, Candidate<S, I, C> access) {
            if (error != null || item != null && !access.isItem(stack, item) || !access.has(stack, type)) return false;
            return switch (mode) {
                case EXISTS -> true;
                case EQUALS -> Objects.equals(expected, access.value(stack, type));
                case CONTAINS -> access.contains(stack, (CompoundTag) expected);
            };
        }
    }

    private enum StackAccess implements Candidate<ItemStack, Item, DataComponentType<?>> {
        INSTANCE;
        @Override public boolean isItem(ItemStack stack, Item item) { return stack.is(item); }
        @Override public boolean has(ItemStack stack, DataComponentType<?> type) { return stack.has(type); }
        @Override public Object value(ItemStack stack, DataComponentType<?> type) { return stack.get(type); }
        @Override public boolean contains(ItemStack stack, CompoundTag fragment) {
            var data = stack.get(DataComponents.CUSTOM_DATA);
            return data != null && data.matchedBy(fragment);
        }
    }
}
