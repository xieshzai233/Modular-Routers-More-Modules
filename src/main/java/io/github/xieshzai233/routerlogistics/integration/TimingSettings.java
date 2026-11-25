package io.github.xieshzai233.routerlogistics.integration;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import io.github.xieshzai233.routerlogistics.RouterLogistics;
import net.minecraft.core.component.DataComponentType;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.world.item.ItemStack;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.registries.DeferredRegister;

/** Timings are stored on the host, separate from both stock controls and transfer bookkeeping. */
public record TimingSettings(int delay, int cooldown) {
    public static final int MAX_TICKS = 1_000_000;
    public static final int DEFAULT_COOLDOWN = 20;
    public static final TimingSettings DEFAULT = new TimingSettings(0, DEFAULT_COOLDOWN);

    public static final Codec<TimingSettings> CODEC = RecordCodecBuilder.create(builder -> builder.group(
            Codec.intRange(0, MAX_TICKS).optionalFieldOf("delay", 0).forGetter(TimingSettings::delay),
            Codec.intRange(0, MAX_TICKS).optionalFieldOf("cooldown", DEFAULT_COOLDOWN).forGetter(TimingSettings::cooldown)
    ).apply(builder, TimingSettings::new));
    public static final StreamCodec<RegistryFriendlyByteBuf, TimingSettings> STREAM_CODEC = StreamCodec.composite(
            ByteBufCodecs.VAR_INT, TimingSettings::delay, ByteBufCodecs.VAR_INT, TimingSettings::cooldown, TimingSettings::new);

    // Keep plain timing values and the codec usable without bootstrapping game registries.
    private static final class Registration {
        private static final DeferredRegister.DataComponents COMPONENTS = DeferredRegister.createDataComponents(
                net.minecraft.core.registries.Registries.DATA_COMPONENT_TYPE, RouterLogistics.ID);
        private static final java.util.function.Supplier<DataComponentType<TimingSettings>> TIMING =
                COMPONENTS.registerComponentType("timing", builder -> builder.persistent(CODEC).networkSynchronized(STREAM_CODEC));
    }

    public TimingSettings {
        delay = Math.clamp(delay, 0, MAX_TICKS);
        cooldown = Math.clamp(cooldown, 0, MAX_TICKS);
    }

    public static void register(IEventBus bus) { RouterLogistics.registerWithLegacyAliases(Registration.COMPONENTS, bus); }

    public static TimingSettings read(ItemStack stack) {
        var configured = stack.get(Registration.TIMING.get());
        if (configured != null) return configured;
        var legacy = SettingsStore.config(stack);
        return legacy.contains("cooldown", net.minecraft.nbt.Tag.TAG_ANY_NUMERIC)
                ? new TimingSettings(0, legacy.getInt("cooldown")) : DEFAULT;
    }

    static void save(ItemStack stack, TimingSettings settings) { stack.set(Registration.TIMING.get(), settings); }
}
