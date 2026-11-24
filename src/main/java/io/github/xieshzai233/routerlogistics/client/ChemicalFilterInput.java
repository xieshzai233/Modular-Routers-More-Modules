package io.github.xieshzai233.routerlogistics.client;

import java.util.Optional;

import io.github.xieshzai233.routerlogistics.integration.ChemicalFilterEdit;
import io.github.xieshzai233.routerlogistics.integration.ChemicalModuleOptions;
import me.desht.modularrouters.client.gui.module.ModuleScreen;
import me.desht.modularrouters.container.FilterSlot;
import me.desht.modularrouters.logic.filter.Filter;
import net.neoforged.neoforge.network.PacketDistributor;

final class ChemicalFilterInput {
    private ChemicalFilterInput() {}

    static boolean applies(ModuleScreen screen) {
        return screen.getMenu().getLocator().getModuleStack(net.minecraft.client.Minecraft.getInstance().player)
                .getItem() instanceof ChemicalModuleOptions;
    }

    static boolean click(ModuleScreen screen, double mouseX, double mouseY, int button) {
        if ((button != 0 && button != 1) || !applies(screen)) return false;
        var menu = screen.getMenu();
        double x = mouseX - screen.getGuiLeft(), y = mouseY - screen.getGuiTop();
        for (int i = 0; i < Filter.FILTER_SIZE; i++) {
            if (menu.getSlot(i) instanceof FilterSlot slot && x >= slot.x && x < slot.x + 16
                    && y >= slot.y && y < slot.y + 16) {
                PacketDistributor.sendToServer(new ChemicalFilterEdit(menu.containerId, i, Optional.empty()));
                return true;
            }
        }
        return false;
    }
}
