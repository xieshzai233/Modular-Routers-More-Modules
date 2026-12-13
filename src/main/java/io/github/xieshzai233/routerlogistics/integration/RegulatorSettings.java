package io.github.xieshzai233.routerlogistics.integration;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import io.github.xieshzai233.routerlogistics.RouterLogistics;
import me.desht.modularrouters.core.ModDataComponents;
import net.minecraft.core.component.DataComponentType;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.ItemContainerContents;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.registries.DeferredRegister;

import java.util.HashMap;
import java.util.Map;
import java.util.function.Supplier;

public record RegulatorSettings(boolean individual, StockLimits common, Map<ResourceLocation, StockLimits> overrides) {
    private static final Codec<StockLimits> LIMITS = RecordCodecBuilder.create(b -> b.group(
            Codec.intRange(0, StockLimits.MAX).fieldOf("low").forGetter(StockLimits::low),
            Codec.intRange(0, StockLimits.MAX).fieldOf("high").forGetter(StockLimits::high),
            Codec.BOOL.fieldOf("exact").forGetter(StockLimits::exact)
    ).apply(b, StockLimits::new));
    public static final Codec<RegulatorSettings> CODEC = RecordCodecBuilder.create(b -> b.group(
            Codec.BOOL.fieldOf("individual").forGetter(RegulatorSettings::individual),
            LIMITS.fieldOf("common").forGetter(RegulatorSettings::common),
            Codec.unboundedMap(ResourceLocation.CODEC, LIMITS).fieldOf("overrides").forGetter(RegulatorSettings::overrides)
    ).apply(b, RegulatorSettings::new));
    private static final class Registration {
        private static final DeferredRegister.DataComponents TYPES = DeferredRegister.createDataComponents(
                net.minecraft.core.registries.Registries.DATA_COMPONENT_TYPE, RouterLogistics.ID);
        private static final Supplier<DataComponentType<RegulatorSettings>> TYPE =
                TYPES.registerComponentType("advanced_regulator", builder -> builder.persistent(CODEC));
    }
    private static final RegulatorSettings DEFAULT = new RegulatorSettings(false, StockLimits.DEFAULT, Map.of());

    public RegulatorSettings { overrides = Map.copyOf(overrides); }
    public static void register(IEventBus bus) { Registration.TYPES.register(bus); }
    public static RegulatorSettings read(ItemStack module) { return module.getOrDefault(Registration.TYPE.get(), DEFAULT); }
    public void save(ItemStack module) { module.set(Registration.TYPE.get(), this); }

    public static ResourceLocation key(ItemStack stack) { return BuiltInRegistries.ITEM.getKey(stack.getItem()); }

    public StockLimits forItem(ResourceLocation key) {
        return individual ? overrides.getOrDefault(key, common) : common;
    }

    public StockLimits resolve(ItemStack item, ItemStack module) {
        if (!individual || !overrides.containsKey(key(item))) return common;
        var filter = module.getOrDefault(ModDataComponents.FILTER.get(), ItemContainerContents.EMPTY);
        return filter.stream().anyMatch(s -> s.is(item.getItem())) ? forItem(key(item)) : common;
    }

    public RegulatorSettings change(boolean separate, ItemStack item, StockLimits limits) {
        if (!separate) return new RegulatorSettings(false, limits, overrides);
        if (item.isEmpty()) return new RegulatorSettings(true, common, overrides);
        var next = new HashMap<>(overrides);
        next.put(key(item), limits);
        return new RegulatorSettings(true, common, next);
    }
}
