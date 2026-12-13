package io.github.xieshzai233.routerlogistics;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Supplier;

import com.mojang.logging.LogUtils;
import io.github.xieshzai233.routerlogistics.integration.ArsNouveauIntegration;
import io.github.xieshzai233.routerlogistics.integration.ChemicalFilterEdit;
import io.github.xieshzai233.routerlogistics.integration.ComponentFilter;
import io.github.xieshzai233.routerlogistics.integration.ComponentFilterEdit;
import io.github.xieshzai233.routerlogistics.integration.ComponentFilterMenu;
import io.github.xieshzai233.routerlogistics.integration.ComponentRule;
import io.github.xieshzai233.routerlogistics.integration.ComponentSampleMatch;
import io.github.xieshzai233.routerlogistics.integration.LogisticsAugments;
import io.github.xieshzai233.routerlogistics.integration.LogisticsUpgrades;
import io.github.xieshzai233.routerlogistics.integration.LogisticsModule;
import io.github.xieshzai233.routerlogistics.integration.MekanismIntegration;
import net.neoforged.fml.ModList;
import io.github.xieshzai233.routerlogistics.integration.FluidModule3;
import io.github.xieshzai233.routerlogistics.integration.RouterLogisticsRecipeTypes;
import io.github.xieshzai233.routerlogistics.integration.PlayerPowerEdit;
import io.github.xieshzai233.routerlogistics.integration.PlayerPowerModule;
import io.github.xieshzai233.routerlogistics.integration.PlayerPowerSettings;
import me.desht.modularrouters.container.ModuleMenu;
import net.minecraft.core.registries.Registries;
import net.minecraft.world.inventory.MenuType;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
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
    public static final String ID = "mr_more_modules";
    private static final String LEGACY_ID = "routerlogistics";
    public static final Logger LOGGER = LogUtils.getLogger();
    private static final DeferredRegister.Items ITEMS = DeferredRegister.createItems(ID);
    private static final DeferredRegister<CreativeModeTab> TABS = DeferredRegister.create(Registries.CREATIVE_MODE_TAB, ID);
    private static final DeferredRegister<MenuType<?>> MENUS = DeferredRegister.create(Registries.MENU, ID);
    public static final Supplier<MenuType<ModuleMenu>> LOGISTICS_MENU = MENUS.register("logistics_module",
            () -> IMenuTypeExtension.create((id, inv, buf) -> new ModuleMenu(singleMenuType(), id, inv, buf)));
    public static final Supplier<MenuType<ModuleMenu>> DISTRIBUTION_MENU = MENUS.register("logistics_distribution",
            () -> IMenuTypeExtension.create((id, inv, buf) -> new ModuleMenu(distributionMenuType(), id, inv, buf)));

    public static final Supplier<MenuType<ModuleMenu>> FLUID_MENU = MENUS.register("logistics_fluid",
            () -> IMenuTypeExtension.create((id, inv, buf) -> new ModuleMenu(fluidMenuType(), id, inv, buf)));

    public static final Supplier<MenuType<ModuleMenu>> PLAYER_POWER_MENU = MENUS.register("player_power",
            () -> IMenuTypeExtension.create((id, inv, buf) -> new ModuleMenu(playerPowerMenuType(), id, inv, buf)));

    public static final Supplier<MenuType<ModuleMenu>> SOURCE_MENU = MENUS.register("source_module",
            () -> IMenuTypeExtension.create((id, inv, buf) -> new ModuleMenu(sourceMenuType(), id, inv, buf)));
    public static final Supplier<MenuType<ComponentFilterMenu>> COMPONENT_FILTER_MENU = MENUS.register("component_filter",
            () -> IMenuTypeExtension.create(ComponentFilterMenu::new));

    private static MenuType<ModuleMenu> sourceMenuType() { return SOURCE_MENU.get(); }
    private static MenuType<ModuleMenu> playerPowerMenuType() { return PLAYER_POWER_MENU.get(); }
    private static MenuType<ModuleMenu> fluidMenuType() { return FLUID_MENU.get(); }
    private static MenuType<ModuleMenu> singleMenuType() { return LOGISTICS_MENU.get(); }
    private static MenuType<ModuleMenu> distributionMenuType() { return DISTRIBUTION_MENU.get(); }

    private static final Supplier<FluidModule3> FLUID_MK3 = ITEMS.register("fluid_module_mk3", FluidModule3::new);
    public static final Supplier<LogisticsAugments.AdvancedRegulator> ADVANCED_REGULATOR = ITEMS.register("advanced_regulator_augment", LogisticsAugments.AdvancedRegulator::new);
    public static final Supplier<LogisticsAugments.Timing> TIMING_AUGMENT = ITEMS.register("timing_augment", LogisticsAugments.Timing::new);
    public static final Supplier<LogisticsAugments.ChemicalTransfer> CHEMICAL_TRANSFER_AUGMENT = ITEMS.register("chemical_transfer_augment", LogisticsAugments.ChemicalTransfer::new);
    public static final Supplier<LogisticsUpgrades.ChemicalTransfer> CHEMICAL_TRANSFER_UPGRADE = ITEMS.register("chemical_transfer_upgrade", LogisticsUpgrades.ChemicalTransfer::new);
    private static final List<Supplier<? extends Item>> BASE_ITEMS = List.of(
            ITEMS.register("fluid_distribution_module", LogisticsModule::new), FLUID_MK3, TIMING_AUGMENT, ADVANCED_REGULATOR,
            ITEMS.register("player_power_module_mk1", () -> new PlayerPowerModule(false)),
            ITEMS.register("player_power_module_mk2", () -> new PlayerPowerModule(true)),
            ITEMS.register("component_filter", ComponentFilter::new));

    public RouterLogistics(IEventBus modBus) {
        // Chemical-only items stay out of the creative tab when Mekanism is absent.
        List<Supplier<? extends Item>> chemicalItems = new ArrayList<>();
        if (ModList.get().isLoaded("mekanism")) {
            chemicalItems.addAll(MekanismIntegration.registerModules(ITEMS));
            chemicalItems.add(CHEMICAL_TRANSFER_AUGMENT);
            chemicalItems.add(CHEMICAL_TRANSFER_UPGRADE);
        }
        Supplier<? extends Item> sourceModule = ModList.get().isLoaded("ars_nouveau")
                ? ArsNouveauIntegration.register(ITEMS) : null;
        TABS.register("logistics", () -> CreativeModeTab.builder()
                .title(Component.translatable("itemGroup.mr_more_modules"))
                .icon(() -> new ItemStack(FLUID_MK3.get()))
                .displayItems((parameters, output) -> {
                    BASE_ITEMS.forEach(item -> output.accept(item.get()));
                    chemicalItems.forEach(item -> output.accept(item.get()));
                    if (sourceModule != null) output.accept(sourceModule.get());
                }).build());
        registerWithLegacyAliases(ITEMS, modBus);
        registerWithLegacyAliases(TABS, modBus);
        registerWithLegacyAliases(MENUS, modBus);
        RouterLogisticsRecipeTypes.register(modBus);
        PlayerPowerSettings.register(modBus);
        ComponentRule.register(modBus);
        ComponentSampleMatch.register(modBus);
        modBus.addListener(ComponentFilterEdit::register);
        modBus.addListener(PlayerPowerEdit::register);
        modBus.addListener(ChemicalFilterEdit::register);
        io.github.xieshzai233.routerlogistics.integration.RegulatorSettings.register(modBus);
        modBus.addListener(io.github.xieshzai233.routerlogistics.integration.RegulatorEdit::register);
        io.github.xieshzai233.routerlogistics.integration.TimingSettings.register(modBus);
        modBus.addListener(io.github.xieshzai233.routerlogistics.integration.TimingEdit::register);
    }

    /** Keep the v0.5.x item and data-component names readable without duplicate registry instances. */
    public static void registerWithLegacyAliases(DeferredRegister<?> register, IEventBus bus) {
        for (var entry : register.getEntries()) {
            ResourceLocation id = entry.getId();
            register.addAlias(ResourceLocation.fromNamespaceAndPath(LEGACY_ID, id.getPath()), id);
        }
        register.register(bus);
    }
}
