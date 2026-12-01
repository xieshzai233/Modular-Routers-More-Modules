package io.github.xieshzai233.routerlogistics.integration;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import io.github.xieshzai233.routerlogistics.RouterLogistics;
import java.util.Locale;
import java.util.Objects;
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
        /** Every patched component of the sample must be present and equal on the target. */
        ALL,
        /** At least one patched component of the sample must be present and equal on the target. */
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

    private static final DeferredRegister.DataComponents TYPES = DeferredRegister.createDataComponents(
            Registries.DATA_COMPONENT_TYPE, RouterLogistics.ID);
    private static final java.util.function.Supplier<DataComponentType<ComponentSampleMatch>> SETTINGS =
            TYPES.registerComponentType("component_sample_match",
                    b -> b.persistent(CODEC).networkSynchronized(STREAM_CODEC));
    private static final java.util.function.Supplier<DataComponentType<ItemStack>> SAMPLE =
            TYPES.registerComponentType("component_sample",
                    b -> b.persistent(ItemStack.CODEC).networkSynchronized(ItemStack.STREAM_CODEC));

    public static void register(IEventBus bus) { RouterLogistics.registerWithLegacyAliases(TYPES, bus); }

    public static ItemStack sample(ItemStack filter) { return filter.getOrDefault(SAMPLE.get(), ItemStack.EMPTY); }

    static void storeSample(ItemStack filter, ItemStack sample) {
        filter.set(SAMPLE.get(), sample.isEmpty() ? ItemStack.EMPTY : sample.copyWithCount(1));
    }

    public static ComponentSampleMatch read(ItemStack filter) {
        return filter.getOrDefault(SETTINGS.get(), DEFAULT);
    }

    static void write(ItemStack filter, ComponentSampleMatch match) { filter.set(SETTINGS.get(), match); }

    static boolean hasSample(ItemStack filter) { return !sample(filter).isEmpty(); }

    /** Mirrors Sophisticated Storage's FilterLogic.stackMatchesFilter, plus the AND/OR component mode. */
    public boolean matches(ItemStack stack, ItemStack filter) {
        var sample = sample(filter);
        if (sample.isEmpty() || !stack.is(sample.getItem())) return false;
        if (matchDurability && stack.getDamageValue() != sample.getDamageValue()) return false;
        if (!matchComponents) return true;
        var patched = sample.getComponentsPatch();
        if (patched.isEmpty()) return nbtMode == NbtMode.ALL;
        for (var entry : patched.entrySet()) {
            boolean equal = componentEquals(sample, stack, entry.getKey());
            if (nbtMode == NbtMode.ANY ? equal : !equal) return nbtMode == NbtMode.ANY;
        }
        return nbtMode == NbtMode.ALL;
    }

    private static boolean componentEquals(ItemStack sample, ItemStack target, DataComponentType<?> type) {
        if (type == DataComponents.CUSTOM_DATA) {
            // Modded identity data: compare the raw tag; count, damage and other runtime fields stay out.
            return Objects.equals(sample.get(DataComponents.CUSTOM_DATA), target.get(DataComponents.CUSTOM_DATA));
        }
        return Objects.equals(sample.get(type), target.get(type));
    }
}
