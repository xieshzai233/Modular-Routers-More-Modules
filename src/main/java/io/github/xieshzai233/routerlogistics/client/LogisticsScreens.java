package io.github.xieshzai233.routerlogistics.client;

import io.github.xieshzai233.routerlogistics.RouterLogistics;
import io.github.xieshzai233.routerlogistics.integration.ChemicalModuleOptions;
import io.github.xieshzai233.routerlogistics.integration.ComponentFilterEdit;
import io.github.xieshzai233.routerlogistics.integration.StockRouting;
import io.github.xieshzai233.routerlogistics.integration.TimingEdit;
import me.desht.modularrouters.core.ModDataComponents;
import me.desht.modularrouters.logic.settings.TransferDirection;
import net.minecraft.client.renderer.item.ItemProperties;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.fml.event.lifecycle.FMLClientSetupEvent;
import net.neoforged.neoforge.client.event.RegisterMenuScreensEvent;

@EventBusSubscriber(modid = RouterLogistics.ID, bus = EventBusSubscriber.Bus.MOD, value = Dist.CLIENT)
public final class LogisticsScreens {
    private LogisticsScreens() {}

    @SubscribeEvent
    public static void registerDistributorModels(FMLClientSetupEvent event) {
        event.enqueueWork(() -> {
            ComponentFilterEdit.setClientReceiver(ComponentFilterScreen::receive);
            TimingEdit.setClientReceiver(TimingControls::receive);
            var property = ResourceLocation.fromNamespaceAndPath(RouterLogistics.ID, "distribution_input");
            for (String id : java.util.List.of("chemical_distribution_module", "fluid_distribution_module")) {
                // The chemical distributor is not registered if Mekanism is absent.
                BuiltInRegistries.ITEM.getOptional(ResourceLocation.fromNamespaceAndPath(RouterLogistics.ID, id))
                        .ifPresent(item -> ItemProperties.register(item, property, (stack, level, entity, seed) ->
                                StockRouting.settings(stack).direction() == TransferDirection.TO_ROUTER ? 1f : 0f));
            }
        });
    }

    @SubscribeEvent
    public static void register(RegisterMenuScreensEvent event) {
        event.register(RouterLogistics.LOGISTICS_MENU.get(), ChemicalDirectionScreen::new);
        event.register(RouterLogistics.FLUID_MENU.get(), StockFluidScreen::new);
        event.register(RouterLogistics.PLAYER_POWER_MENU.get(), PlayerPowerScreen::new);
        event.register(RouterLogistics.SOURCE_MENU.get(), SourceModuleScreen::new);
        event.register(RouterLogistics.COMPONENT_FILTER_MENU.get(), ComponentFilterScreen::new);
        event.<me.desht.modularrouters.container.ModuleMenu, StockDistributorScreen>register(
                RouterLogistics.DISTRIBUTION_MENU.get(), (menu, inventory, title) -> {
            var stack = menu.getLocator().getModuleStack(inventory.player);
            if (!stack.has(ModDataComponents.DISTRIBUTOR_SETTINGS.get())) {
                stack.set(ModDataComponents.DISTRIBUTOR_SETTINGS.get(), StockRouting.settings(stack));
            }
            return stack.getItem() instanceof ChemicalModuleOptions ? new ChemicalDistributorScreen(menu, inventory, title)
                    : new StockDistributorScreen(menu, inventory, title);
        });
    }
}
