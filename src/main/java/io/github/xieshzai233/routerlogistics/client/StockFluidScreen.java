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

    StockFluidScreen(ModuleMenu menu, Inventory inventory, Component title) {
        super(menu, inventory, title);
    }

    @Override public void init() {
        flush();
        super.init();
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
        if (pendingTicks > 0 && --pendingTicks == 0) sendToServer();
    }

    @Override public boolean mouseClicked(double x, double y, int button) { flush(); return super.mouseClicked(x, y, button); }
    @Override public boolean keyPressed(int key, int scan, int modifiers) {
        if (key == org.lwjgl.glfw.GLFW.GLFW_KEY_ESCAPE || me.desht.modularrouters.client.util.ClientUtil.isInvKey(key)
                || me.desht.modularrouters.client.ModularRoutersClient.keybindConfigure.getKey().getValue() == key) flush();
        return super.keyPressed(key, scan, modifiers);
    }
    @Override public void onClose() { flush(); super.onClose(); }
    @Override public void removed() { flush(); super.removed(); }

    private void flush() { if (pendingTicks > 0) sendToServer(); }
}
