package io.github.xieshzai233.routerlogistics.integration;

import java.util.function.Supplier;

import io.github.xieshzai233.routerlogistics.RouterLogistics;
import net.minecraft.core.registries.Registries;
import net.minecraft.world.item.crafting.RecipeSerializer;
import net.minecraft.world.item.crafting.SimpleCraftingRecipeSerializer;
import net.neoforged.neoforge.registries.DeferredRegister;

public final class RouterLogisticsRecipeTypes {
    private static final DeferredRegister<RecipeSerializer<?>> SERIALIZERS =
            DeferredRegister.create(Registries.RECIPE_SERIALIZER, RouterLogistics.ID);
    public static final Supplier<SimpleCraftingRecipeSerializer<SafeModuleResetRecipe>> SAFE_MODULE_RESET =
            SERIALIZERS.register("safe_module_reset", () -> new SimpleCraftingRecipeSerializer<>(SafeModuleResetRecipe::new));
    public static final Supplier<RecipeSerializer<ChemicalTierRecipe>> CHEMICAL_TIER =
            SERIALIZERS.register("chemical_tier", ChemicalTierRecipe.Serializer::new);

    private RouterLogisticsRecipeTypes() {}

    public static void register(net.neoforged.bus.api.IEventBus modBus) { RouterLogistics.registerWithLegacyAliases(SERIALIZERS, modBus); }
}
