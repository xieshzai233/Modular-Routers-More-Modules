package io.github.xieshzai233.routerlogistics.client;

import me.desht.modularrouters.client.gui.module.FluidModuleScreen;
import me.desht.modularrouters.container.ModuleMenu;
import me.desht.modularrouters.core.ModDataComponents;
import net.minecraft.core.component.DataComponentPatch;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.Inventory;

/** The native fluid screen, with pending number edits sent before its native navigation handlers. */
final class StockFluidScreen extends FluidModuleScreen {
    private int pendingTicks;
    private final TimingControls timing;

    StockFluidScreen(ModuleMenu menu, Inventory inventory, Component title) {
        super(menu, inventory, title);
        timing = new TimingControls(menu, moduleItemStack);
    }

    @Override public void init() {
        flush();
        boolean side = TimingControls.side(width, imageWidth);
        int screenWidth = width, screenHeight = height;
        if (side) width -= TimingControls.SIDE_WIDTH + TimingControls.GAP;
        else height -= TimingControls.BOTTOM_HEIGHT + TimingControls.GAP;
        try { super.init(); }
        finally { width = screenWidth; height = screenHeight; }
        timing.init(font, leftPos, topPos, imageWidth, imageHeight, side, getMouseOverHelp(), this::addRenderableWidget);
    }

    @Override protected void sendModuleSettingsDelayed(int delay) { pendingTicks = delay; }

    @Override public void sendToServer() {
        pendingTicks = 0;
        // Mirror fluid fields so rebuilding the same screen reads the edits just sent.
        var patch = DataComponentPatch.builder();
        buildComponentPatch(patch);
        var settings = patch.build().get(ModDataComponents.FLUID_SETTINGS.get());
        if (settings != null) settings.ifPresent(value -> moduleItemStack.set(ModDataComponents.FLUID_SETTINGS.get(), value));
        super.sendToServer();
    }

    @Override public void containerTick() {
        super.containerTick();
        timing.tick();
        if (pendingTicks > 0 && --pendingTicks == 0) sendToServer();
    }

    @Override public boolean mouseClicked(double x, double y, int button) { timing.flush(); flush(); return super.mouseClicked(x, y, button); }
    @Override public boolean keyPressed(int key, int scan, int modifiers) {
        timing.beforeKey(key);
        if (key == org.lwjgl.glfw.GLFW.GLFW_KEY_ESCAPE || me.desht.modularrouters.client.util.ClientUtil.isInvKey(key)
                || me.desht.modularrouters.client.ModularRoutersClient.keybindConfigure.getKey().getValue() == key) flush();
        return super.keyPressed(key, scan, modifiers);
    }
    @Override public void onClose() { timing.flush(); flush(); super.onClose(); }
    @Override public void removed() { timing.flush(); flush(); super.removed(); }

    private void flush() { if (pendingTicks > 0) sendToServer(); }

    @Override protected void renderBg(net.minecraft.client.gui.GuiGraphics graphics, float partial, int mx, int my) {
        // The stock fluid background already draws the router and water bucket around its arrow.
        super.renderBg(graphics, partial, mx, my);
        timing.render(graphics, font);
    }

    @Override protected boolean hasClickedOutside(double x, double y, int left, int top, int button) {
        return !timing.contains(x, y) && super.hasClickedOutside(x, y, left, top, button);
    }
}
