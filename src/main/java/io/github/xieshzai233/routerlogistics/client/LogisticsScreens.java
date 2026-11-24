package io.github.xieshzai233.routerlogistics.client;

import io.github.xieshzai233.routerlogistics.RouterLogistics;
import io.github.xieshzai233.routerlogistics.integration.StockRouting;
import me.desht.modularrouters.client.gui.module.DistributorModuleScreen;
import me.desht.modularrouters.core.ModDataComponents;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.RegisterMenuScreensEvent;

@EventBusSubscriber(modid = RouterLogistics.ID, bus = EventBusSubscriber.Bus.MOD, value = Dist.CLIENT)
public final class LogisticsScreens {
    private LogisticsScreens() {}

    @SubscribeEvent
    public static void register(RegisterMenuScreensEvent event) {
        event.register(RouterLogistics.LOGISTICS_MENU.get(), ChemicalDirectionScreen::new);
        event.register(RouterLogistics.FLUID_MENU.get(), StockFluidScreen::new);
        event.<me.desht.modularrouters.container.ModuleMenu, DistributorModuleScreen>register(
                RouterLogistics.DISTRIBUTION_MENU.get(), (menu, inventory, title) -> {
            var stack = menu.getLocator().getModuleStack(inventory.player);
            if (!stack.has(ModDataComponents.DISTRIBUTOR_SETTINGS.get())) {
                stack.set(ModDataComponents.DISTRIBUTOR_SETTINGS.get(), StockRouting.settings(stack));
            }
            return new DistributorModuleScreen(menu, inventory, title);
        });
    }
}
