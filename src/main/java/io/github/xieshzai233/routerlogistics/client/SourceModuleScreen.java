package io.github.xieshzai233.routerlogistics.client;

import com.hollingsworth.arsnouveau.common.items.data.BlockFillContents;
import com.hollingsworth.arsnouveau.setup.registry.BlockRegistry;
import com.hollingsworth.arsnouveau.setup.registry.DataComponentRegistry;
import io.github.xieshzai233.routerlogistics.integration.SourceRouting;
import me.desht.modularrouters.client.gui.module.ModuleScreen;
import me.desht.modularrouters.client.gui.widgets.button.TexturedToggleButton;
import me.desht.modularrouters.client.util.XYPoint;
import me.desht.modularrouters.container.ModuleMenu;
import me.desht.modularrouters.core.ModDataComponents;
import me.desht.modularrouters.logic.settings.TransferDirection;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.core.component.DataComponentPatch;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.item.ItemStack;

/** Preserve the native target/augment and inventory layout, adding the Source direction control. */
final class SourceModuleScreen extends ModuleScreen {
    private TransferDirection direction;
    private final ItemStack jarPreview;

    SourceModuleScreen(ModuleMenu menu, Inventory inventory, Component title) {
        super(menu, inventory, title);
        direction = SourceRouting.direction(moduleItemStack);
        jarPreview = SourceJarPreview.create();
    }

    @Override public void init() {
        super.init();
        TransferDirectionIcons.addHelp(this, false,
                Component.translatable("gui.mr_more_modules.source.hint", SourceRouting.PER_RUN));
        addRenderableWidget(new TexturedToggleButton(leftPos + TransferDirectionIcons.BUTTON_X,
                topPos + TransferDirectionIcons.BUTTON_Y, 16, 16, direction == TransferDirection.TO_ROUTER, this::sendToServer) {
            {
                setTooltips(directionTooltip("output"), directionTooltip("input"));
            }

            @Override protected XYPoint getTextureXY() { return new XYPoint(isToggled() ? 160 : 176, 16); }

            @Override public void toggle() {
                super.toggle();
                direction = isToggled() ? TransferDirection.TO_ROUTER : TransferDirection.FROM_ROUTER;
                moduleItemStack.set(ModDataComponents.FLUID_SETTINGS.get(), SourceRouting.settings(direction));
            }
        });
    }

    private static Component directionTooltip(String mode) {
        return Component.translatable("gui.mr_more_modules.source." + mode).append("\n")
                .append(Component.translatable("gui.mr_more_modules.source.hint", SourceRouting.PER_RUN));
    }

    @Override protected void renderBg(GuiGraphics graphics, float partialTicks, int mouseX, int mouseY) {
        super.renderBg(graphics, partialTicks, mouseX, mouseY);
        TransferDirectionIcons.renderRouter(graphics, leftPos, topPos);
        TransferDirectionIcons.renderTarget(graphics, leftPos, topPos, jarPreview);
    }

    /** Link Ars types only when an Ars module screen is actually opened. */
    private static final class SourceJarPreview {
        private static ItemStack create() {
            var stack = new ItemStack(BlockRegistry.SOURCE_JAR.get());
            // A detached display stack selects the half-full baked model; no inventory or tank is modified.
            stack.set(DataComponentRegistry.BLOCK_FILL_CONTENTS, new BlockFillContents(5_000));
            return stack;
        }
    }

    @Override protected void buildComponentPatch(DataComponentPatch.Builder builder) {
        super.buildComponentPatch(builder);
        builder.set(ModDataComponents.FLUID_SETTINGS.get(), SourceRouting.settings(direction));
    }
}
