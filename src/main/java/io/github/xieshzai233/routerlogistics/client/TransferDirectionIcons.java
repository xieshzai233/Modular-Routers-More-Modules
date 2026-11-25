package io.github.xieshzai233.routerlogistics.client;

import me.desht.modularrouters.core.ModBlocks;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ItemStack;

/** Decorative item models around the stock distributor's 16px direction button. */
final class TransferDirectionIcons {
    static final int BUTTON_X = 147, BUTTON_Y = 43;
    private static final int ICON_STEP = 20;
    private static final ItemStack ROUTER = new ItemStack(ModBlocks.MODULAR_ROUTER.get());

    private TransferDirectionIcons() {}

    static ItemStack ultimateChemicalTank() {
        // Resolve by ID so the shared client screens do not link against optional Mekanism classes.
        return BuiltInRegistries.ITEM.getOptional(ResourceLocation.fromNamespaceAndPath("mekanism", "ultimate_chemical_tank"))
                .map(ItemStack::new).orElse(ItemStack.EMPTY);
    }

    static void renderRouter(GuiGraphics graphics, int left, int top) {
        graphics.renderItem(ROUTER, left + BUTTON_X - ICON_STEP, top + BUTTON_Y);
    }

    static void renderTarget(GuiGraphics graphics, int left, int top, ItemStack target) {
        if (!target.isEmpty()) graphics.renderItem(target, left + BUTTON_X + ICON_STEP, top + BUTTON_Y);
    }
}
