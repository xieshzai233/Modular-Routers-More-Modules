package io.github.xieshzai233.routerlogistics.integration;

import io.github.xieshzai233.routerlogistics.logic.ChemicalMode;
import me.desht.modularrouters.block.tile.ModularRouterBlockEntity;
import net.minecraft.network.chat.Component;
import net.neoforged.neoforge.event.level.BlockEvent;
import net.neoforged.neoforge.event.level.ExplosionEvent;

/** Protects stored chemicals without turning a mode-removal callback into a drop on chunk unload. */
public final class ChemicalBufferProtection {
    private ChemicalBufferProtection() {}

    public static void onBreak(BlockEvent.BreakEvent event) {
        if (event.getLevel().getBlockEntity(event.getPos()) instanceof ModularRouterBlockEntity router
                && ChemicalMode.hasProtectedContents(router)) {
            event.setCanceled(true);
            event.getPlayer().displayClientMessage(Component.translatable("gui.routerlogistics.drain_before_break"), true);
        }
    }

    public static void onExplosion(ExplosionEvent.Detonate event) {
        event.getAffectedBlocks().removeIf(pos -> event.getLevel().isLoaded(pos)
                && event.getLevel().getBlockEntity(pos) instanceof ModularRouterBlockEntity router
                && ChemicalMode.hasProtectedContents(router));
    }
}
