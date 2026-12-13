package io.github.xieshzai233.routerlogistics.mixin;

import io.github.xieshzai233.routerlogistics.client.RegulatorPanel;
import me.desht.modularrouters.client.gui.MouseOverHelp;
import me.desht.modularrouters.client.gui.module.ModuleScreen;
import me.desht.modularrouters.container.ModuleMenu;
import me.desht.modularrouters.core.ModDataComponents;
import me.desht.modularrouters.logic.settings.ModuleSettings;
import net.minecraft.core.component.DataComponentPatch;
import net.minecraft.world.item.ItemStack;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.Inventory;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mutable;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(value = ModuleScreen.class, remap = false)
abstract class ModuleScreenMixin extends AbstractContainerScreen<ModuleMenu> {
    @Shadow @Final @Mutable private MouseOverHelp mouseOverHelp;
    @Shadow @Final @Mutable private ModuleSettings settings;
    @Shadow @Final protected ItemStack moduleItemStack;
    @Shadow protected abstract void buildComponentPatch(DataComponentPatch.Builder builder);
    @Unique private RegulatorPanel moreModules$panel;

    protected ModuleScreenMixin(ModuleMenu menu, Inventory inv, Component title) { super(menu, inv, title); }

    @Inject(method = "init", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/client/gui/screens/inventory/AbstractContainerScreen;init()V", shift = At.Shift.AFTER))
    private void moreModules$layout(CallbackInfo ci) {
        if (moreModules$panel != null || RegulatorPanel.installed(menu)) {
            // The original help object retains absolute coordinates across init calls.
            mouseOverHelp = new MouseOverHelp(this);
        }
        if (!RegulatorPanel.installed(menu)) {
            moreModules$panel = null;
            return;
        }
        int panelWidth = Math.min(154, width - imageWidth - 4);
        leftPos = (width - imageWidth - panelWidth - 4) / 2;
        moreModules$panel = new RegulatorPanel(this, leftPos + imageWidth + 4, topPos, panelWidth);
        addRenderableWidget(moreModules$panel.helpButton);
    }

    @Inject(method = "containerTick", at = @At("TAIL"))
    private void moreModules$refresh(CallbackInfo ci) {
        if (RegulatorPanel.installed(menu) != (moreModules$panel != null)) {
            // Rebuilding from the opening snapshot would undo changes to the left-hand controls.
            var draft = DataComponentPatch.builder();
            buildComponentPatch(draft);
            var type = ModDataComponents.COMMON_MODULE_SETTINGS.get();
            settings = draft.build().get(type).orElseThrow();
            moduleItemStack.set(type, settings);
            rebuildWidgets();
        }
    }

    @Inject(method = "renderBg", at = @At("TAIL"))
    private void moreModules$render(GuiGraphics graphics, float tick, int mx, int my, CallbackInfo ci) {
        if (moreModules$panel != null) moreModules$panel.draw(graphics, mx, my);
    }

    @Inject(method = "mouseClicked", at = @At("HEAD"), cancellable = true)
    private void moreModules$click(double x, double y, int button, CallbackInfoReturnable<Boolean> ci) {
        if (moreModules$panel != null && moreModules$panel.click(x, y, button)) ci.setReturnValue(true);
    }

    @Inject(method = "getMouseOverHelp", at = @At("HEAD"), cancellable = true)
    private void moreModules$help(CallbackInfoReturnable<MouseOverHelp> ci) {
        if (moreModules$panel != null && moreModules$panel.helpButton.isToggled()) ci.setReturnValue(moreModules$panel.help);
    }
}
