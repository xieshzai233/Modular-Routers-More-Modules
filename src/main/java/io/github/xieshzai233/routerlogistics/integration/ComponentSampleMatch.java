package io.github.xieshzai233.routerlogistics.integration;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import io.github.xieshzai233.routerlogistics.RouterLogistics;
import java.util.Locale;
import java.util.Objects;
import java.util.Set;
import java.util.function.Predicate;
import net.minecraft.core.component.DataComponentType;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.util.StringRepresentable;
import net.minecraft.world.item.ItemStack;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.network.codec.NeoForgeStreamCodecs;
import net.neoforged.neoforge.registries.DeferredRegister;

/**
 * Sophisticated-Storage-style exact sample matching: the filter holds a ghost copy of a real item and
 * compares item identity, optionally durability, and optionally components (with AND/OR semantics).
 * The sample stack itself lives in its own component so no SNBT size limit applies.
 */
public record ComponentSampleMatch(boolean matchDurability, boolean matchComponents, NbtMode nbtMode) {
    public enum NbtMode implements StringRepresentable {
        /** Every compared component of the sample must be present and equal on the target. */
        ALL,
        /** At least one compared component of the sample must be present and equal on the target. */
        ANY;

        @Override public String getSerializedName() { return name().toLowerCase(Locale.ROOT); }
    }

    public static final ComponentSampleMatch DEFAULT = new ComponentSampleMatch(false, true, NbtMode.ALL);

    private static final Codec<ComponentSampleMatch> CODEC = RecordCodecBuilder.create(b -> b.group(
            Codec.BOOL.optionalFieldOf("match_durability", false).forGetter(ComponentSampleMatch::matchDurability),
            Codec.BOOL.optionalFieldOf("match_components", true).forGetter(ComponentSampleMatch::matchComponents),
            StringRepresentable.fromEnum(NbtMode::values).optionalFieldOf("nbt_mode", NbtMode.ALL).forGetter(ComponentSampleMatch::nbtMode)
    ).apply(b, ComponentSampleMatch::new));

    static final StreamCodec<RegistryFriendlyByteBuf, ComponentSampleMatch> STREAM_CODEC = StreamCodec.composite(
            ByteBufCodecs.BOOL, ComponentSampleMatch::matchDurability,
            ByteBufCodecs.BOOL, ComponentSampleMatch::matchComponents,
            NeoForgeStreamCodecs.enumCodec(NbtMode.class), ComponentSampleMatch::nbtMode, ComponentSampleMatch::new);

    /** Held separately so the comparison rules load without the registry events used during mod loading. */
    private static final class Registration {
        private static final DeferredRegister.DataComponents TYPES = DeferredRegister.createDataComponents(
                Registries.DATA_COMPONENT_TYPE, RouterLogistics.ID);
        private static final java.util.function.Supplier<DataComponentType<ComponentSampleMatch>> SETTINGS =
                TYPES.registerComponentType("component_sample_match",
                        b -> b.persistent(CODEC).networkSynchronized(STREAM_CODEC));
        private static final java.util.function.Supplier<DataComponentType<ItemStack>> SAMPLE =
                TYPES.registerComponentType("component_sample",
                        b -> b.persistent(ItemStack.CODEC).networkSynchronized(ItemStack.STREAM_CODEC));
    }

    public static void register(IEventBus bus) { RouterLogistics.registerWithLegacyAliases(Registration.TYPES, bus); }

    public static ItemStack sample(ItemStack filter) {
        return filter.getOrDefault(Registration.SAMPLE.get(), ItemStack.EMPTY);
    }

    /** The sample component codec rejects empty stacks, so clearing removes the component instead. */
    static void storeSample(ItemStack filter, ItemStack sample) {
        if (sample == null || sample.isEmpty()) clearSample(filter);
        else filter.set(Registration.SAMPLE.get(), sample.copyWithCount(1));
    }

    static void clearSample(ItemStack filter) { filter.remove(Registration.SAMPLE.get()); }

    public static ComponentSampleMatch read(ItemStack filter) {
        return filter.getOrDefault(Registration.SETTINGS.get(), DEFAULT);
    }

    static void write(ItemStack filter, ComponentSampleMatch match) { filter.set(Registration.SETTINGS.get(), match); }

    static boolean hasSample(ItemStack filter) { return !sample(filter).isEmpty(); }

    /**
     * Rejects samples that would keep growing (a filter holding a sample, or anything that cannot travel in a
     * container). Nesting filters would otherwise copy the whole stack again on every save.
     */
    static boolean acceptableSample(ItemStack sample) {
        if (sample == null || sample.isEmpty()) return true;
        if (sample.getItem() instanceof ComponentFilter || hasSample(sample)) return false;
        return sample.getItem().canFitInsideContainerItems();
    }

    /**
     * Read-only view of the fields the comparison needs. The key type is generic so unit tests can use plain
     * strings instead of component types (which cannot be built without the game's registries).
     */
    interface SampleAccess<S, K> {
        boolean sameItem(S sample, S target);
        int damage(S stack);
        Set<K> patchedKeys(S stack);
        Object component(S stack, K type);
    }

    private static final class Stacks implements SampleAccess<ItemStack, DataComponentType<?>> {
        @Override public boolean sameItem(ItemStack sample, ItemStack target) { return target.is(sample.getItem()); }
        @Override public int damage(ItemStack stack) { return stack.getDamageValue(); }
        @Override public Set<DataComponentType<?>> patchedKeys(ItemStack stack) {
            Set<DataComponentType<?>> keys = new java.util.LinkedHashSet<>();
            for (var entry : stack.getComponentsPatch().entrySet()) keys.add(entry.getKey());
            return keys;
        }
        @Override public Object component(ItemStack stack, DataComponentType<?> type) { return stack.get(type); }
    }

    private static final Stacks STACKS = new Stacks();

    /** Compile once per filter. Damage is a separate constraint and never a vote in ANY mode. */
    static <S, K> Predicate<S> compileCore(SampleAccess<S, K> access, S sample, boolean matchDurability,
                                           boolean matchComponents, NbtMode mode, K damageKey) {
        int damage = matchDurability ? access.damage(sample) : 0;
        var keys = matchComponents
                ? access.patchedKeys(sample).stream().filter(key -> !Objects.equals(key, damageKey)).toList()
                : java.util.List.<K>of();
        return target -> {
            if (!access.sameItem(sample, target)) return false;
            if (matchDurability && damage != access.damage(target)) return false;
            // No non-damage patches means there is no component constraint in either mode.
            for (int i = 0; i < keys.size(); i++) {
                K key = keys.get(i);
                boolean equal = Objects.equals(access.component(sample, key), access.component(target, key));
                if (mode == NbtMode.ANY && equal) return true;
                if (mode == NbtMode.ALL && !equal) return false;
            }
            return mode == NbtMode.ALL || keys.isEmpty();
        };
    }

    Predicate<ItemStack> compile(ItemStack filter) {
        var sample = sample(filter).copy();
        if (sample.isEmpty()) return stack -> false;
        return compileCore(STACKS, sample, matchDurability, matchComponents, nbtMode, DataComponents.DAMAGE);
    }

    public boolean matches(ItemStack stack, ItemStack filter) {
        return !stack.isEmpty() && compile(filter).test(stack);
    }
}
