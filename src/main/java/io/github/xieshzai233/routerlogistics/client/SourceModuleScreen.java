package io.github.xieshzai233.routerlogistics.client;

import io.github.xieshzai233.routerlogistics.integration.SourceRouting;
import me.desht.modularrouters.client.gui.module.ModuleScreen;
import me.desht.modularrouters.container.ModuleMenu;
import me.desht.modularrouters.core.ModDataComponents;
import me.desht.modularrouters.logic.settings.TransferDirection;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.core.component.DataComponentPatch;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.Inventory;

/** Preserve the native target/augment and inventory layout, adding the Source direction control. */
final class SourceModuleScreen extends ModuleScreen {
    private TransferDirection direction;

    SourceModuleScreen(ModuleMenu menu, Inventory inventory, Component title) {
        super(menu, inventory, title);
        direction = SourceRouting.direction(moduleItemStack);
    }

    @Override public void init() {
        super.init();
        var button = addRenderableWidget(Button.builder(directionLabel(), b -> {
            direction = direction == TransferDirection.TO_ROUTER ? TransferDirection.FROM_ROUTER : TransferDirection.TO_ROUTER;
            moduleItemStack.set(ModDataComponents.FLUID_SETTINGS.get(), SourceRouting.settings(direction));
            b.setMessage(directionLabel());
            sendToServer();
        }).bounds(leftPos + 118, topPos + 40, 68, 20).build());
        button.setTooltip(Tooltip.create(Component.translatable("gui.routerlogistics.source.hint", SourceRouting.PER_RUN)));
    }

    private Component directionLabel() {
        return Component.translatable("gui.routerlogistics.source." + (direction == TransferDirection.TO_ROUTER ? "input" : "output"));
    }

    @Override protected void buildComponentPatch(DataComponentPatch.Builder builder) {
        super.buildComponentPatch(builder);
        builder.set(ModDataComponents.FLUID_SETTINGS.get(), SourceRouting.settings(direction));
    }
}
