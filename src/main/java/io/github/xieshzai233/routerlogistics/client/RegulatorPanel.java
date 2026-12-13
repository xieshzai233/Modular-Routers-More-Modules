package io.github.xieshzai233.routerlogistics.client;

import io.github.xieshzai233.routerlogistics.RouterLogistics;
import io.github.xieshzai233.routerlogistics.integration.RegulatorEdit;
import io.github.xieshzai233.routerlogistics.integration.RegulatorSettings;
import io.github.xieshzai233.routerlogistics.integration.StockLimits;
import me.desht.modularrouters.client.gui.MouseOverHelp;
import me.desht.modularrouters.container.ModuleMenu;
import me.desht.modularrouters.item.augment.AugmentItem;
import me.desht.modularrouters.util.MiscUtil;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.network.PacketDistributor;

/** The nine icons mirror ghost slots. Clicking never moves an inventory stack. */
public final class RegulatorPanel {
    private static final String KEY = "gui.mr_more_modules.regulator.";
    private static final ResourceLocation FRAME = MiscUtil.RL("textures/gui/router.png");
    private static final ResourceLocation WIDGETS = MiscUtil.RL("textures/gui/widgets.png");
    private static final int INK = 0xff404040;
    private final Font font = Minecraft.getInstance().font;
    private final ModuleMenu menu;
    private final int x, y, width, half;
    public final MouseOverHelp.Button helpButton;
    public final MouseOverHelp help;
    private int selected;
    private RegulatorSettings settings;

    public static boolean installed(ModuleMenu menu) {
        for (int i = ModuleMenu.AUGMENT_START; i < ModuleMenu.AUGMENT_START + AugmentItem.SLOTS; i++) {
            if (menu.getSlot(i).getItem().is(RouterLogistics.ADVANCED_REGULATOR.get())) return true;
        }
        return false;
    }

    public RegulatorPanel(AbstractContainerScreen<ModuleMenu> screen, int x, int y, int width) {
        menu = screen.getMenu();
        this.x = x;
        this.y = y;
        this.width = width;
        half = width / 2;
        settings = RegulatorSettings.read(host());
        helpButton = new MouseOverHelp.Button(x + width - 18, y + 1);
        help = new MouseOverHelp(screen);
        help.setActive(true);
        region(6, 20, width - 6, 39, "tabs");
        region(6, 44, 60, 98, "items");
        region(63, 44, width - 6, 98, "mode");
        region(6, 103, half - 1, 132, "low");
        region(half + 1, 103, width - 6, 132, "high");
        region(6, 136, width - 6, 157, "exact");
    }

    private void region(int l, int t, int r, int b, String name) {
        help.addHelpRegion(x + l, y + t, x + r, y + b, text("help." + name));
    }

    private ItemStack host() { return menu.getLocator().getModuleStack(Minecraft.getInstance().player); }
    private ItemStack sample() { return menu.getSlot(selected).getItem(); }
    private StockLimits limits() {
        return settings.forItem(RegulatorSettings.key(sample()));
    }

    private static Component text(String key, Object... args) { return Component.translatable(KEY + key, args); }

    private void save(int slot, StockLimits value) {
        var item = slot >= 0 ? sample() : ItemStack.EMPTY;
        settings = settings.change(slot != -2, item, value);
        var module = host();
        if (!module.isEmpty()) settings.save(module);
        PacketDistributor.sendToServer(new RegulatorEdit(menu.containerId, slot, RegulatorSettings.key(item),
                value.low(), value.high(), value.exact()));
    }

    public boolean click(double mx, double my, int button) {
        if (mx < x || my < y || mx >= x + width || my >= y + 198) return false;
        int u = (int) mx - x, v = (int) my - y;
        if (button != 0) return true;
        if (helpButton.isMouseOver(mx, my)) {
            helpButton.onClick(mx, my);
            return true;
        }
        if (helpButton.isToggled()) return true;
        if (v >= 20 && v < 39 && u >= 6 && u < width - 6) {
            if (settings.individual() != (u >= half)) save(u >= half ? -1 : -2, settings.common());
            return true;
        }
        if (u >= 6 && u < 60 && v >= 44 && v < 98) {
            int index = (u - 6) / 18 + 3 * ((v - 44) / 18);
            if (!menu.getSlot(index).getItem().isEmpty()) {
                selected = index;
                if (!settings.individual()) save(-1, settings.common());
            }
            return true;
        }
        if (settings.individual() && sample().isEmpty()) return true;
        var old = limits();
        var next = old;
        if (v >= 114 && v < 132) {
            int start = u < half ? 6 : half + 1;
            int end = u < half ? half - 1 : width - 6;
            int step = Screen.hasControlDown() ? 64 : Screen.hasShiftDown() ? 10 : 1;
            if (u >= start && u < start + 14) next = old.adjust(u < half, -step);
            if (u < end && u >= end - 14) next = old.adjust(u < half, step);
        } else if (v >= 137 && v < 155 && u >= width - 24 && u < width - 6) {
            next = new StockLimits(old.low(), old.high(), !old.exact());
        }
        if (!next.equals(old)) save(settings.individual() ? selected : -2, next);
        return true;
    }

    public void draw(GuiGraphics g, int mx, int my) {
        if (sample().isEmpty()) {
            for (int i = 0; i < 9; i++) if (menu.getSlot(i).hasItem()) { selected = i; break; }
        }
        g.pose().pushPose();
        g.pose().translate(x, y, 0);
        // Slice the original router frame to preserve both bevels at smaller GUI scales.
        for (int row = 0; row < 198; ) {
            int h = row == 0 ? 5 : row == 192 ? 6 : Math.min(32, 192 - row);
            int v = row == 0 ? 0 : row == 192 ? 180 : 5;
            g.blit(FRAME, 0, row, 0, v, width - 6, h);
            g.blit(FRAME, width - 6, row, 170, v, 6, h);
            row += h;
        }
        var icon = RouterLogistics.ADVANCED_REGULATOR.get().getDefaultInstance();
        g.renderItem(icon, 5, 2);
        label(g, text("title"), 21, width - 19, 6);
        boolean separate = settings.individual();
        tab(g, 6, half - 1, "common", !separate);
        tab(g, half + 1, width - 6, "individual", separate);
        for (int i = 0; i < 9; i++) {
            int sx = 6 + i % 3 * 18, sy = 44 + i / 3 * 18;
            RouterPanel.slot(g, sx, sy);
            g.renderItem(menu.getSlot(i).getItem(), sx + 1, sy + 1);
            if (separate && i == selected && !sample().isEmpty()) g.renderOutline(sx, sy, 18, 18, 0xfffbdf61);
            if (mx >= x + sx && mx < x + sx + 18 && my >= y + sy && my < y + sy + 18)
                g.fill(sx + 1, sy + 1, sx + 17, sy + 17, 0x60ffffff);
        }
        label(g, separate ? sample().isEmpty() ? text("select") : sample().getHoverName() : text("all"), 63, width - 5, 48);
        label(g, text("mode"), 63, width - 5, 66);
        bevel(g, 63, 77, width - 6, 95, 0xff999999);
        label(g, text("range"), 64, width - 7, 82);
        var rule = limits();
        number(g, 6, half - 1, "low", rule.low());
        number(g, half + 1, width - 6, "high", rule.high());
        g.drawString(font, text("exact"), 7, 142, INK, false);
        int background = mx >= x + width - 24 && mx < x + width - 6 && my >= y + 137 && my < y + 155 ? 32 : 16;
        g.blit(WIDGETS, width - 23, 138, background, 0, 16, 16);
        g.blit(WIDGETS, width - 23, 138, rule.exact() ? 32 : 48, 32, 16, 16);
        g.fill(6, 162, width - 6, 191, 0xffaaaaaa);
        g.renderOutline(6, 162, width - 12, 29, 0xffeeeeee);
        label(g, text("start", rule.low()), 8, width - 8, 167);
        label(g, text(rule.exact() ? "stop" : "batch", rule.high()), 8, width - 8, 179);
        g.pose().popPose();
    }

    private void label(GuiGraphics g, Component value, int l, int r, int top) {
        RouterPanel.centered(g, font, value, (l + r) / 2, top, r - l, INK);
    }

    private void tab(GuiGraphics g, int l, int r, String key, boolean active) {
        bevel(g, l, 20, r, 39, active ? 0xff343434 : 0xff858585);
        RouterPanel.centered(g, font, text(key), (l + r) / 2, 25, r - l - 3, 0xffffffff);
    }

    private void number(GuiGraphics g, int l, int r, String key, int value) {
        label(g, text(key), l, r, 103);
        g.fill(l, 114, r, 132, 0xff101010);
        g.fill(l, 131, r, 132, 0xffffffff);
        // Use one bar of the stock equality glyph and the matching plus glyph.
        g.blit(WIDGETS, l + 1, 121, 146, 20, 12, 4);
        g.blit(WIDGETS, r - 13, 117, 130, 18, 12, 12);
        String digits = Integer.toString(value);
        float scale = Math.min(1f, (r - l - 28f) / font.width(digits));
        g.pose().pushPose();
        g.pose().translate((l + r) / 2f, 123 - 4 * scale, 0);
        g.pose().scale(scale, scale, 1);
        g.drawCenteredString(font, digits, 0, 0, 0xffffffff);
        g.pose().popPose();
    }

    private static void bevel(GuiGraphics g, int l, int t, int r, int b, int color) {
        g.fill(l, t, r, b, 0xff191919);
        g.fill(l + 1, t + 1, r - 1, b - 1, 0xffcccccc);
        g.fill(l + 2, t + 2, r - 1, b - 1, color);
    }
}
