package io.github.xieshzai233.routerlogistics.integration;

import com.mojang.serialization.MapCodec;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.NonNullList;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.CraftingBookCategory;
import net.minecraft.world.item.crafting.CraftingInput;
import net.minecraft.world.item.crafting.CraftingRecipe;
import net.minecraft.world.item.crafting.Ingredient;
import net.minecraft.world.item.crafting.RecipeSerializer;
import net.minecraft.world.item.crafting.ShapelessRecipe;
import net.minecraft.world.level.Level;

/** Retains the original data-driven ingredients and result; guards only the module input. */
public record ChemicalTierRecipe(ShapelessRecipe recipe) implements CraftingRecipe {
    private boolean safeInput(CraftingInput input) {
        int modules = 0;
        for (int i = 0; i < input.size(); i++) {
            var stack = input.getItem(i);
            if (stack.getItem() instanceof ChemicalModuleOptions) {
                if (!ModuleDataPolicy.pristineForTierConversion(stack)) return false;
                modules++;
            }
        }
        return modules == 1;
    }

    @Override public boolean matches(CraftingInput input, Level level) {
        return safeInput(input) && recipe.matches(input, level);
    }

    @Override public ItemStack assemble(CraftingInput input, HolderLookup.Provider registries) {
        return safeInput(input) ? recipe.assemble(input, registries) : ItemStack.EMPTY;
    }

    @Override public CraftingBookCategory category() { return recipe.category(); }
    @Override public String getGroup() { return recipe.getGroup(); }
    @Override public boolean canCraftInDimensions(int w, int h) { return recipe.canCraftInDimensions(w, h); }
    @Override public ItemStack getResultItem(HolderLookup.Provider registries) { return recipe.getResultItem(registries); }
    @Override public NonNullList<Ingredient> getIngredients() { return recipe.getIngredients(); }
    @Override public RecipeSerializer<?> getSerializer() { return RouterLogisticsRecipeTypes.CHEMICAL_TIER.get(); }

    public static final class Serializer implements RecipeSerializer<ChemicalTierRecipe> {
        @Override public MapCodec<ChemicalTierRecipe> codec() {
            return RecipeSerializer.SHAPELESS_RECIPE.codec().xmap(ChemicalTierRecipe::new, ChemicalTierRecipe::recipe);
        }
        @Override public StreamCodec<RegistryFriendlyByteBuf, ChemicalTierRecipe> streamCodec() {
            return RecipeSerializer.SHAPELESS_RECIPE.streamCodec().map(ChemicalTierRecipe::new, ChemicalTierRecipe::recipe);
        }
    }
}
