package io.github.xieshzai233.routerlogistics.client;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

import io.github.xieshzai233.routerlogistics.RouterLogistics;
import io.github.xieshzai233.routerlogistics.integration.ChemicalFilterEdit;
import io.github.xieshzai233.routerlogistics.integration.ChemicalFilterSamples;
import io.github.xieshzai233.routerlogistics.integration.LogisticsAugments;
import me.desht.modularrouters.client.gui.module.ModuleScreen;
import me.desht.modularrouters.container.FilterSlot;
import me.desht.modularrouters.logic.filter.Filter;
import mezz.jei.api.IModPlugin;
import mezz.jei.api.JeiPlugin;
import mezz.jei.api.gui.handlers.IGhostIngredientHandler;
import mezz.jei.api.ingredients.ITypedIngredient;
import mezz.jei.api.registration.IGuiHandlerRegistration;
import mekanism.api.chemical.ChemicalStack;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.Rect2i;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ItemStack;
import net.neoforged.fml.ModList;
import net.neoforged.neoforge.network.PacketDistributor;

/** JEI-only entry point. Players without JEI can still mark a sample with a normal container. */
@JeiPlugin
public final class ChemicalFilterJei implements IModPlugin {
    @Override public ResourceLocation getPluginUid() {
        return ResourceLocation.fromNamespaceAndPath(RouterLogistics.ID, "chemical_filter");
    }

    @Override public void registerGuiHandlers(IGuiHandlerRegistration registration) {
        if (!ModList.get().isLoaded("mekanism")) return;
        registration.addGhostIngredientHandler(ChemicalDirectionScreen.class, new Ghosts<>());
        registration.addGhostIngredientHandler(ChemicalDistributorScreen.class, new Ghosts<>());
    }

    private static final class Ghosts<S extends ModuleScreen> implements IGhostIngredientHandler<S> {
        @Override public <I> List<Target<I>> getTargetsTyped(S screen, ITypedIngredient<I> ingredient, boolean doStart) {
            var menu = screen.getMenu();
            var player = Minecraft.getInstance().player;
            if (player == null) return List.of();
            boolean radiationSafety = LogisticsAugments.RadiationSafety.isInstalled(menu.getLocator().getModuleStack(player));
            ResourceLocation id = switch (ingredient.getIngredient()) {
                case ChemicalStack stack -> ChemicalFilterSamples.sampleId(stack, radiationSafety);
                case ItemStack stack -> ChemicalFilterSamples.idFromContainer(stack, radiationSafety);
                default -> null;
            };
            if (id == null) return List.of();
            List<Target<I>> targets = new ArrayList<>();
            for (int i = 0; i < Filter.FILTER_SIZE; i++) {
                if (!(menu.getSlot(i) instanceof FilterSlot slot)) continue;
                int index = i;
                var area = new Rect2i(screen.getGuiLeft() + slot.x, screen.getGuiTop() + slot.y, 16, 16);
                targets.add(new Target<>() {
                    @Override public Rect2i getArea() { return area; }
                    @Override public void accept(I unused) {
                        PacketDistributor.sendToServer(new ChemicalFilterEdit(menu.containerId, index, Optional.of(id)));
                    }
                });
            }
            return targets;
        }

        @Override public void onComplete() {}
    }
}
