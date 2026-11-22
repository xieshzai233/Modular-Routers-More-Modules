package io.github.xieshzai233.routerlogistics;

import java.util.List;
import java.util.function.Supplier;

import com.mojang.logging.LogUtils;
import io.github.xieshzai233.routerlogistics.integration.LogisticsModule;
import io.github.xieshzai233.routerlogistics.integration.MekanismIntegration;
import net.neoforged.fml.ModList;
import io.github.xieshzai233.routerlogistics.integration.FluidModule3;
import io.github.xieshzai233.routerlogistics.integration.LogisticsCommands;
import net.neoforged.neoforge.common.NeoForge;
import io.github.xieshzai233.routerlogistics.integration.LogisticsModule.Kind;
import io.github.xieshzai233.routerlogistics.mode.RouterModes;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.CreativeModeTab;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.common.Mod;
import net.neoforged.neoforge.registries.DeferredRegister;
import org.slf4j.Logger;

@Mod(RouterLogistics.ID)
public final class RouterLogistics {
    public static final String ID = "routerlogistics";
    public static final Logger LOGGER = LogUtils.getLogger();
    private static final DeferredRegister.Items ITEMS = DeferredRegister.createItems(ID);
    private static final DeferredRegister<CreativeModeTab> TABS = DeferredRegister.create(Registries.CREATIVE_MODE_TAB, ID);
    private static final Supplier<FluidModule3> FLUID_MK3 = ITEMS.register("fluid_module_mk3", FluidModule3::new);
    private static final List<Supplier<? extends Item>> BASE_ITEMS = List.of(
            module("remote_condition_module", Kind.CONDITION),
            module("timing_module", Kind.TIMER),
            module("energy_dispatch_module", Kind.ENERGY),
            module("fluid_distribution_module", Kind.FLUID), FLUID_MK3);

    private static Supplier<LogisticsModule> module(String id, Kind kind) {
        return ITEMS.register(id, () -> new LogisticsModule(kind));
    }

    private final RouterModes modes = new RouterModes();

    public RouterLogistics(IEventBus modBus) {
        NeoForge.EVENT_BUS.addListener(modes::onExecute);
        List<Supplier<? extends Item>> chemicalItems = ModList.get().isLoaded("mekanism")
                ? MekanismIntegration.registerModules(ITEMS) : List.of();
        TABS.register("logistics", () -> CreativeModeTab.builder()
                .title(Component.translatable("itemGroup.routerlogistics"))
                .icon(() -> new ItemStack(FLUID_MK3.get()))
                .displayItems((parameters, output) -> {
                    BASE_ITEMS.forEach(item -> output.accept(item.get()));
                    chemicalItems.forEach(item -> output.accept(item.get()));
                }).build());
        ITEMS.register(modBus);
        TABS.register(modBus);
        NeoForge.EVENT_BUS.addListener(LogisticsCommands::register);
    }
}
