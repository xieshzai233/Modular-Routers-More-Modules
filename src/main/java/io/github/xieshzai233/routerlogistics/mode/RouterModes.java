package io.github.xieshzai233.routerlogistics.mode;

import me.desht.modularrouters.api.event.ExecuteModuleEvent;
import me.desht.modularrouters.block.tile.ModularRouterBlockEntity;
import me.desht.modularrouters.logic.compiled.CompiledModule;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.item.Item;

/** Dispatches opted-in modes at the existing MR module-execution event. */
public final class RouterModes {
    private final ModeRegistry<Item, Mode> registry = new ModeRegistry<>();

    public enum Result { PASS, HANDLED_IDLE, HANDLED_ACTIVE }

    @FunctionalInterface
    public interface Mode {
        Result execute(ModularRouterBlockEntity router, CompiledModule module);
    }

    public void register(Item marker, Mode mode) {
        registry.register(marker, mode);
    }

    public void onExecute(ExecuteModuleEvent event) {
        if (registry.isEmpty() || event.isCanceled() || event.isExecuted()) return;
        var router = event.getRouter();
        if (!(router.getLevel() instanceof ServerLevel)) return;
        var upgrades = router.getUpgrades();
        var markers = new java.util.ArrayList<Item>(upgrades.getSlots());
        for (int slot = 0; slot < upgrades.getSlots(); slot++) {
            var stack = upgrades.getStackInSlot(slot);
            if (!stack.isEmpty()) markers.add(stack.getItem());
        }
        Result result = registry.select(markers).map(mode -> mode.execute(router, event.getModule())).orElse(Result.PASS);
        if (result == Result.PASS) return;
        event.setExecuted(result == Result.HANDLED_ACTIVE);
        event.setCanceled(true);
    }
}
