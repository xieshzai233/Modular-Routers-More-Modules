package io.github.xieshzai233.routerlogistics.integration;

import me.desht.modularrouters.recipe.ResetModuleRecipe;
import net.minecraft.core.HolderLookup;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.CraftingBookCategory;
import net.minecraft.world.item.crafting.CraftingInput;
import net.minecraft.world.item.crafting.RecipeSerializer;
import net.minecraft.world.level.Level;

/** Compatibility replacement for Modular Routers' generic reset recipe. */
public final class SafeModuleResetRecipe extends ResetModuleRecipe {
    public SafeModuleResetRecipe(CraftingBookCategory category) { super(category); }

    @Override public boolean matches(CraftingInput input, Level level) {
        for (int slot = 0; slot < input.size(); slot++) {
            ItemStack stack = input.getItem(slot);
            if (stack.getItem() instanceof PlayerPowerModule && !PlayerPowerModule.canUnbind(stack)) return false;
            if (!stack.isEmpty() && !ModuleDataPolicy.resetAllowed(stack)) return false;
        }
        return super.matches(input, level);
    }

    @Override public ItemStack assemble(CraftingInput input, HolderLookup.Provider registries) {
        if (!matches(input, null)) return ItemStack.EMPTY;
        for (int slot = 0; slot < input.size(); slot++) {
            ItemStack stack = input.getItem(slot);
            if (stack.getItem() instanceof PlayerPowerModule) return PlayerPowerModule.unbind(stack);
        }
        return super.assemble(input, registries);
    }

    @Override public RecipeSerializer<?> getSerializer() { return RouterLogisticsRecipeTypes.SAFE_MODULE_RESET.get(); }
}
