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
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.core.component.DataComponentPatch;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.item.ItemStack;

/** Stock common module GUI with only the stock distributor's input/output button. */
final class ChemicalDirectionScreen extends ModuleScreen {
    private boolean pull;
    private final TimingControls timing;
    private final ItemStack directionTarget;

    ChemicalDirectionScreen(ModuleMenu menu, Inventory inv, Component title) {
        super(menu, inv, title);
        timing = new TimingControls(menu, moduleItemStack);
        directionTarget = TransferDirectionIcons.ultimateChemicalTank();
        pull = StockRouting.settings(moduleItemStack).direction() == TransferDirection.TO_ROUTER;
    }

    @Override public void init() {
        boolean side = TimingControls.side(width, imageWidth);
        int screenWidth = width, screenHeight = height;
        if (side) width -= TimingControls.SIDE_WIDTH + TimingControls.GAP;
        else height -= TimingControls.BOTTOM_HEIGHT + TimingControls.GAP;
        try { super.init(); }
        finally { width = screenWidth; height = screenHeight; }
        timing.init(font, leftPos, topPos, imageWidth, imageHeight, side, getMouseOverHelp(), this::addRenderableWidget);
        TransferDirectionIcons.addHelp(this, false,
                Component.translatable("gui.mr_more_modules.transfer.chemical"));
        addRenderableWidget(new TexturedToggleButton(leftPos + TransferDirectionIcons.BUTTON_X,
                topPos + TransferDirectionIcons.BUTTON_Y, 16, 16, pull, this::sendToServer) {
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

    @Override protected void renderBg(GuiGraphics graphics, float partial, int mx, int my) {
        super.renderBg(graphics, partial, mx, my);
        TransferDirectionIcons.renderRouter(graphics, leftPos, topPos);
        TransferDirectionIcons.renderTarget(graphics, leftPos, topPos, directionTarget);
        timing.render(graphics, font);
    }

    @Override protected boolean hasClickedOutside(double x, double y, int left, int top, int button) {
        return !timing.contains(x, y) && super.hasClickedOutside(x, y, left, top, button);
    }

    @Override public void containerTick() { super.containerTick(); timing.tick(); }
    @Override public boolean mouseClicked(double x, double y, int button) {
        timing.flush();
        return ChemicalFilterInput.click(this, x, y, button) || super.mouseClicked(x, y, button);
    }
    @Override public boolean keyPressed(int key, int scan, int modifiers) {
        timing.beforeKey(key);
        return super.keyPressed(key, scan, modifiers);
    }
    @Override public void onClose() { timing.flush(); super.onClose(); }
    @Override public void removed() { timing.flush(); super.removed(); }
}
