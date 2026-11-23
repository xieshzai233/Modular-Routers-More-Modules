package io.github.xieshzai233.routerlogistics;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Supplier;

import com.mojang.logging.LogUtils;
import io.github.xieshzai233.routerlogistics.integration.LogisticsAugments;
import io.github.xieshzai233.routerlogistics.integration.LogisticsUpgrades;
import io.github.xieshzai233.routerlogistics.integration.LogisticsModule;
import io.github.xieshzai233.routerlogistics.integration.MekanismIntegration;
import net.neoforged.fml.ModList;
import io.github.xieshzai233.routerlogistics.integration.FluidModule3;
import io.github.xieshzai233.routerlogistics.integration.LogisticsCommands;
import io.github.xieshzai233.routerlogistics.integration.LogisticsNetwork;
import me.desht.modularrouters.container.ModuleMenu;
import net.neoforged.neoforge.common.NeoForge;
import io.github.xieshzai233.routerlogistics.integration.LogisticsModule.Kind;
import net.minecraft.core.registries.Registries;
import net.minecraft.world.inventory.MenuType;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.CreativeModeTab;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.common.Mod;
import net.neoforged.neoforge.common.extensions.IMenuTypeExtension;
import net.neoforged.neoforge.registries.DeferredRegister;
import org.slf4j.Logger;

@Mod(RouterLogistics.ID)
public final class RouterLogistics {
    public static final String ID = "routerlogistics";
    public static final Logger LOGGER = LogUtils.getLogger();
    private static final DeferredRegister.Items ITEMS = DeferredRegister.createItems(ID);
    private static final DeferredRegister<CreativeModeTab> TABS = DeferredRegister.create(Registries.CREATIVE_MODE_TAB, ID);
    private static final DeferredRegister<MenuType<?>> MENUS = DeferredRegister.create(Registries.MENU, ID);
    /** Same menu as a stock module; only the client screen differs, so filter and augment slots keep working. */
    public static final Supplier<MenuType<ModuleMenu>> LOGISTICS_MENU = MENUS.register("logistics_module",
            () -> IMenuTypeExtension.create((id, inv, buf) -> new ModuleMenu(registeredMenuType(), id, inv, buf)));

    private static MenuType<ModuleMenu> registeredMenuType() {
        return LOGISTICS_MENU.get();
    }
    private static final Supplier<FluidModule3> FLUID_MK3 = ITEMS.register("fluid_module_mk3", FluidModule3::new);
    public static final Supplier<LogisticsAugments.RemoteCondition> REMOTE_CONDITION_AUGMENT = ITEMS.register("remote_inventory_augment", LogisticsAugments.RemoteCondition::new);
    public static final Supplier<LogisticsAugments.DualThreshold> DUAL_THRESHOLD_AUGMENT = ITEMS.register("dual_threshold_augment", LogisticsAugments.DualThreshold::new);
    public static final Supplier<LogisticsAugments.Timing> TIMING_AUGMENT = ITEMS.register("timing_augment", LogisticsAugments.Timing::new);
    public static final Supplier<LogisticsAugments.ChemicalTransfer> CHEMICAL_TRANSFER_AUGMENT = ITEMS.register("chemical_transfer_augment", LogisticsAugments.ChemicalTransfer::new);
    public static final Supplier<LogisticsUpgrades.ChemicalTransfer> CHEMICAL_TRANSFER_UPGRADE = ITEMS.register("chemical_transfer_upgrade", LogisticsUpgrades.ChemicalTransfer::new);
    private static final List<Supplier<? extends Item>> BASE_ITEMS = List.of(
            module("remote_condition_module", Kind.CONDITION),
            module("timing_module", Kind.TIMER),
            module("energy_dispatch_module", Kind.ENERGY),
            module("fluid_distribution_module", Kind.FLUID), FLUID_MK3,
            REMOTE_CONDITION_AUGMENT, DUAL_THRESHOLD_AUGMENT, TIMING_AUGMENT);

    private static Supplier<LogisticsModule> module(String id, Kind kind) {
        return ITEMS.register(id, () -> new LogisticsModule(kind));
    }

    public RouterLogistics(IEventBus modBus) {
        // Chemical-only items stay out of the creative tab when Mekanism is absent.
        List<Supplier<? extends Item>> chemicalItems = new ArrayList<>();
        if (ModList.get().isLoaded("mekanism")) {
            chemicalItems.addAll(MekanismIntegration.registerModules(ITEMS));
            chemicalItems.add(CHEMICAL_TRANSFER_AUGMENT);
            chemicalItems.add(CHEMICAL_TRANSFER_UPGRADE);
        }
        TABS.register("logistics", () -> CreativeModeTab.builder()
                .title(Component.translatable("itemGroup.routerlogistics"))
                .icon(() -> new ItemStack(FLUID_MK3.get()))
                .displayItems((parameters, output) -> {
                    BASE_ITEMS.forEach(item -> output.accept(item.get()));
                    chemicalItems.forEach(item -> output.accept(item.get()));
                }).build());
        modBus.addListener(LogisticsNetwork::register);
        ITEMS.register(modBus);
        TABS.register(modBus);
        MENUS.register(modBus);
        NeoForge.EVENT_BUS.addListener(LogisticsCommands::register);
    }
}
