package io.github.xieshzai233.routerlogistics;

import java.util.List;
import java.util.function.Supplier;

import com.mojang.logging.LogUtils;
import com.yuuhamu.routerupgradecore.api.RouterUpgradeCore;
import io.github.xieshzai233.routerlogistics.integration.LogisticsModule;
import io.github.xieshzai233.routerlogistics.integration.ChemicalModule;
import io.github.xieshzai233.routerlogistics.integration.FluidModule3;
import io.github.xieshzai233.routerlogistics.integration.ChemicalBufferProtection;
import io.github.xieshzai233.routerlogistics.integration.LogisticsCommands;
import net.neoforged.neoforge.common.NeoForge;
import io.github.xieshzai233.routerlogistics.integration.LogisticsModule.Kind;
import io.github.xieshzai233.routerlogistics.logic.ChemicalMode;
import io.github.xieshzai233.routerlogistics.mode.RouterModes;
import me.desht.modularrouters.core.ModBlockEntities;
import me.desht.modularrouters.item.upgrade.UpgradeItem;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.CreativeModeTab;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.common.Mod;
import net.neoforged.fml.event.lifecycle.FMLCommonSetupEvent;
import net.neoforged.neoforge.attachment.AttachmentType;
import net.neoforged.neoforge.capabilities.RegisterCapabilitiesEvent;
import net.neoforged.neoforge.registries.DeferredRegister;
import net.neoforged.neoforge.registries.NeoForgeRegistries;
import org.slf4j.Logger;

@Mod(RouterLogistics.ID)
public final class RouterLogistics {
    public static final String ID = "routerlogistics";
    public static final Logger LOGGER = LogUtils.getLogger();
    private static final DeferredRegister.Items ITEMS = DeferredRegister.createItems(ID);
    private static final DeferredRegister<CreativeModeTab> TABS = DeferredRegister.create(Registries.CREATIVE_MODE_TAB, ID);
    private static final DeferredRegister<AttachmentType<?>> ATTACHMENTS =
            DeferredRegister.create(NeoForgeRegistries.ATTACHMENT_TYPES, ID);
    public static final Supplier<AttachmentType<ChemicalMode.Persistent>> CHEMICAL_BUFFER =
            ATTACHMENTS.register("chemical_buffer", () -> AttachmentType.serializable(ChemicalMode.Persistent::new).build());
    public static final Supplier<UpgradeItem> CHEMICAL_UPGRADE =
            ITEMS.register("chemical_mode_upgrade", () -> new UpgradeItem() {});
    private static final List<Supplier<? extends Item>> CREATIVE_ITEMS = List.of(
            CHEMICAL_UPGRADE,
            module("remote_condition_module", Kind.CONDITION),
            module("timing_module", Kind.TIMER),
            module("energy_dispatch_module", Kind.ENERGY),
            module("fluid_distribution_module", Kind.FLUID),
            ITEMS.register("chemical_module_mk1", ChemicalModule::adjacent),
            ITEMS.register("chemical_module_mk2", () -> new ChemicalModule.Bound(ChemicalModule.Variant.REMOTE)),
            ITEMS.register("chemical_module_mk3", () -> new ChemicalModule.Bound(ChemicalModule.Variant.CROSS_DIMENSION)),
            ITEMS.register("chemical_distribution_module", () -> new ChemicalModule.Bound(ChemicalModule.Variant.DISTRIBUTION)),
            ITEMS.register("fluid_module_mk3", FluidModule3::new));

    static {
        TABS.register("logistics", () -> CreativeModeTab.builder()
                .title(Component.translatable("itemGroup.routerlogistics"))
                .icon(() -> new ItemStack(CHEMICAL_UPGRADE.get()))
                .displayItems((parameters, output) -> CREATIVE_ITEMS.forEach(item -> output.accept(item.get())))
                .build());
    }

    private static Supplier<LogisticsModule> module(String id, Kind kind) {
        return ITEMS.register(id, () -> new LogisticsModule(kind));
    }

    private final RouterModes modes = new RouterModes();

    public RouterLogistics(IEventBus modBus) {
        NeoForge.EVENT_BUS.addListener(modes::onExecute);
        ITEMS.register(modBus);
        TABS.register(modBus);
        ATTACHMENTS.register(modBus);
        modBus.addListener(this::setup);
        modBus.addListener(this::capabilities);
        NeoForge.EVENT_BUS.addListener(LogisticsCommands::register);
        NeoForge.EVENT_BUS.addListener(ChemicalBufferProtection::onBreak);
        NeoForge.EVENT_BUS.addListener(ChemicalBufferProtection::onExplosion);
    }

    private void setup(FMLCommonSetupEvent event) {
        event.enqueueWork(() -> RouterUpgradeCore.registerMode(CHEMICAL_UPGRADE.get(), new ChemicalMode(), 0x50CAB1));
    }

    private void capabilities(RegisterCapabilitiesEvent event) {
        event.registerBlockEntity(ChemicalMode.CHEMICAL, ModBlockEntities.MODULAR_ROUTER.get(),
                (router, side) -> RouterUpgradeCore.getActiveCapability(router, ChemicalMode.CHEMICAL, side));
    }
}
