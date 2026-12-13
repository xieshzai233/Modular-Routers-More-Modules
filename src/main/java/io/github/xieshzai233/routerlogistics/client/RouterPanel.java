package io.github.xieshzai233.routerlogistics.client;

import me.desht.modularrouters.client.util.TintColor;
import me.desht.modularrouters.config.ConfigHolder;
import me.desht.modularrouters.util.MiscUtil;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;

/** Reuse the host's router frame, buffer slot and inventory directly, including resource pack changes. */
final class RouterPanel {
    static final int WIDTH = 176;
    static final int TEXT = 0xff404040;
    private static final ResourceLocation ROUTER = MiscUtil.RL("textures/gui/router.png");

    private RouterPanel() {}

    static TintColor tint(TintColor item) {
        if (!ConfigHolder.client.misc.moduleGuiBackgroundTint.get()) return TintColor.WHITE;
        float[] hsb = TintColor.RGBtoHSB(item.getRed(), item.getGreen(), item.getBlue(), null);
        return TintColor.getHSBColor(hsb[0], hsb[1] * 0.5f, hsb[2]);
    }

    static void frame(GuiGraphics g, int x, int y, int height, TintColor tint) {
        g.setColor(tint.getRed() / 255f, tint.getGreen() / 255f, tint.getBlue() / 255f, 1f);
        try {
            // Keep the bevels intact. Only repeat the blank strip above the router's buffer.
            g.blit(ROUTER, x, y, 0, 0, WIDTH, 5);
            for (int row = 5; row < height - 6; row += 32) {
                g.blit(ROUTER, x, y + row, 0, 5, WIDTH, Math.min(32, height - 6 - row));
            }
            g.blit(ROUTER, x, y + height - 6, 0, 180, WIDTH, 6);
        } finally {
            g.setColor(1f, 1f, 1f, 1f);
        }
    }

    static void slot(GuiGraphics g, int x, int y) {
        g.blit(ROUTER, x, y, 7, 39, 18, 18);
    }

    static void inventory(GuiGraphics g, int x, int y) {
        g.blit(ROUTER, x, y, 7, 103, 162, 76);
    }

    static void centered(GuiGraphics g, Font font, Component text, int center, int y, int maxWidth, int color) {
        var line = font.substrByWidth(text, maxWidth);
        g.drawString(font, net.minecraft.locale.Language.getInstance().getVisualOrder(line),
                center - font.width(line) / 2, y, color, false);
    }
}
