package io.github.xieshzai233.routerlogistics.client;

import me.desht.modularrouters.client.gui.module.DistributorModuleScreen;
import me.desht.modularrouters.container.ModuleMenu;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

class StockDistributorScreen extends DistributorModuleScreen {
    private final TimingControls timing;
    private final ItemStack directionTarget;

    StockDistributorScreen(ModuleMenu menu, Inventory inventory, Component title) {
        this(menu, inventory, title, new ItemStack(Items.WATER_BUCKET));
    }

    StockDistributorScreen(ModuleMenu menu, Inventory inventory, Component title, ItemStack directionTarget) {
        super(menu, inventory, title);
        timing = new TimingControls(menu, moduleItemStack);
        this.directionTarget = directionTarget;
    }

    @Override public void init() {
        boolean side = TimingControls.side(width, imageWidth);
        int screenWidth = width, screenHeight = height;
        if (side) width -= TimingControls.SIDE_WIDTH + TimingControls.GAP;
        else height -= TimingControls.BOTTOM_HEIGHT + TimingControls.GAP;
        try { super.init(); }
        finally { width = screenWidth; height = screenHeight; }
        timing.init(font, leftPos, topPos, imageWidth, imageHeight, side, getMouseOverHelp(), this::addRenderableWidget);
        // The host covers the arrow and router, but stops before our target icon.
        TransferDirectionIcons.addHelp(this, true, Component.translatable("gui.mr_more_modules.transfer.target"));
    }

    @Override protected void renderBg(GuiGraphics graphics, float partial, int mx, int my) {
        super.renderBg(graphics, partial, mx, my);
        // Modular Routers renders the left-hand router itself on this screen.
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
