package io.github.xieshzai233.routerlogistics.client;

import io.github.xieshzai233.routerlogistics.integration.StockRouting;
import me.desht.modularrouters.client.gui.module.ModuleScreen;
import me.desht.modularrouters.client.gui.widgets.button.TexturedToggleButton;
import me.desht.modularrouters.client.util.XYPoint;
import me.desht.modularrouters.container.ModuleMenu;
import me.desht.modularrouters.core.ModDataComponents;
import me.desht.modularrouters.logic.compiled.CompiledDistributorModule.DistributorSettings;
import me.desht.modularrouters.logic.compiled.CompiledDistributorModule.DistributionStrategy;
import me.desht.modularrouters.logic.settings.TransferDirection;
import net.minecraft.core.component.DataComponentPatch;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.Inventory;

/** Stock common module GUI with only the stock distributor's input/output button. */
final class ChemicalDirectionScreen extends ModuleScreen {
    private boolean pull;

    ChemicalDirectionScreen(ModuleMenu menu, Inventory inv, Component title) {
        super(menu, inv, title);
        pull = StockRouting.settings(moduleItemStack).direction() == TransferDirection.TO_ROUTER;
    }

    @Override public void init() {
        super.init();
        addRenderableWidget(new TexturedToggleButton(leftPos + 147, topPos + 43, 16, 16, pull, () -> sendToServer()) {
            {
                setTooltips(Component.translatable("modularrouters.itemText.transfer_direction.from_router"),
                        Component.translatable("modularrouters.itemText.transfer_direction.to_router"));
            }
            @Override protected XYPoint getTextureXY() { return new XYPoint(isToggled() ? 160 : 176, 16); }
            @Override public void onPress() {
                pull = !isToggled();
                super.onPress();
            }
        });
    }

    @Override protected void buildComponentPatch(DataComponentPatch.Builder builder) {
        super.buildComponentPatch(builder);
        builder.set(ModDataComponents.DISTRIBUTOR_SETTINGS.get(), new DistributorSettings(DistributionStrategy.ROUND_ROBIN,
                pull ? TransferDirection.TO_ROUTER : TransferDirection.FROM_ROUTER));
    }
}
