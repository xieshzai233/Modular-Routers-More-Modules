package io.github.xieshzai233.routerlogistics.client;

import io.github.xieshzai233.routerlogistics.RouterLogistics;
import io.github.xieshzai233.routerlogistics.integration.TimingEdit;
import io.github.xieshzai233.routerlogistics.integration.TimingSettings;
import me.desht.modularrouters.client.ModularRoutersClient;
import me.desht.modularrouters.client.gui.MouseOverHelp;
import me.desht.modularrouters.client.gui.widgets.textfield.IntegerTextField;
import me.desht.modularrouters.client.util.ClientUtil;
import me.desht.modularrouters.container.ModuleMenu;
import me.desht.modularrouters.item.augment.AugmentItem.AugmentCounter;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.network.PacketDistributor;
import org.apache.commons.lang3.Range;
import org.lwjgl.glfw.GLFW;

/** Shared, optional timing controls; numeric interaction is provided by the regulator's own widget. */
final class TimingControls {
    static final int SIDE_WIDTH = 104, SIDE_HEIGHT = 60, BOTTOM_HEIGHT = 35, GAP = 4;
    private final ModuleMenu menu;
    private final ItemStack stack;
    private TimingSettings values;
    private TimingSettings expected;
    private IntegerTextField delay, cooldown;
    private int delayLeft, cooldownLeft, delayTop, cooldownTop, debounce, mask;
    private int x, y, width, height;
    private boolean visible;
    private int layoutVersion;
    /** Controls open on this container id, so the server's conflict reply can find its editor. */
    private static final java.util.Map<Integer, TimingControls> OPEN = new java.util.HashMap<>();

    TimingControls(ModuleMenu menu, ItemStack stack) {
        this.menu = menu;
        this.stack = stack;
        this.values = TimingSettings.read(stack);
        this.expected = values;
    }

    static boolean side(int screenWidth, int imageWidth) { return screenWidth >= imageWidth + SIDE_WIDTH + GAP; }

    void init(Font font, int left, int top, int imageWidth, int imageHeight, boolean side,
              MouseOverHelp help, java.util.function.Consumer<IntegerTextField> add) {
        x = side ? left + imageWidth + GAP : left;
        y = side ? top : top + imageHeight + GAP;
        width = side ? SIDE_WIDTH : imageWidth;
        height = side ? SIDE_HEIGHT : BOTTOM_HEIGHT;
        delayLeft = x + 7;
        cooldownLeft = side ? delayLeft : x + width / 2 + 4;
        delayTop = y + 8;
        cooldownTop = side ? y + 34 : delayTop;
        delay = field(font, delayLeft, delayTop + 11, "delay", values.delay());
        cooldown = field(font, cooldownLeft, cooldownTop + 11, "cooldown", values.cooldown());
        delay.setResponder(text -> edit(TimingEdit.DELAY, delay.getIntValue()));
        cooldown.setResponder(text -> edit(TimingEdit.COOLDOWN, cooldown.getIntValue()));
        add.accept(delay);
        add.accept(cooldown);
        // The host retains regions on resize. Only the current pair of fields can show help.
        int version = ++layoutVersion;
        help.addHelpRegion(delayLeft, delayTop, delayLeft + 82, delayTop + 24,
                text("delay.hint"), screen -> visible && layoutVersion == version);
        help.addHelpRegion(cooldownLeft, cooldownTop, cooldownLeft + 82, cooldownTop + 24,
                text("cooldown.hint"), screen -> visible && layoutVersion == version);
        OPEN.put(menu.containerId, this);
        refreshVisibility();
    }

    private static IntegerTextField field(Font font, int x, int y, String name, int value) {
        var field = new IntegerTextField(font, x, y, 59, 13, Range.of(0, TimingSettings.MAX_TICKS));
        field.setValue(value);
        field.setIncr(1, 10);
        field.setMessage(text(name));
        field.setTooltip(Tooltip.create(text(name + ".hint")));
        return field;
    }

    void refreshVisibility() {
        if (delay == null) return;
        visible = new AugmentCounter(stack).getAugmentCount(RouterLogistics.TIMING_AUGMENT.get()) > 0;
        delay.setVisible(visible);
        cooldown.setVisible(visible);
        if (!visible) { delay.setFocused(false); cooldown.setFocused(false); }
    }

    void tick() {
        refreshVisibility();
        // Screens only tick while open: a leftover entry whose screen is gone can never be found again
        // by its containerId, so drop it to keep the map bounded. Self keeps ticking while open.
        OPEN.entrySet().removeIf(entry -> entry.getValue() != this && !entry.getValue().menuStillOpen());
        if (debounce > 0 && --debounce == 0) flush();
    }

    private boolean menuStillOpen() {
        var screen = net.minecraft.client.Minecraft.getInstance().screen;
        return screen instanceof me.desht.modularrouters.client.gui.module.ModuleScreen moduleScreen
                && moduleScreen.getMenu().containerId == menu.containerId;
    }

    private void edit(int field, int value) {
        if (!visible) return;
        if (mask == 0) expected = values;
        values = field == TimingEdit.DELAY ? new TimingSettings(value, values.cooldown()) : new TimingSettings(values.delay(), value);
        mask |= field;
        debounce = 5;
    }

    void flush() {
        if (mask == 0) return;
        PacketDistributor.sendToServer(new TimingEdit(menu.containerId, mask, expected, values));
        mask = 0;
        debounce = 0;
    }

    /** The server refused an edit: adopt its values so the next flush compares against fresh expectations. */
    static void receive(TimingEdit.Rejected rejected) {
        OPEN.entrySet().removeIf(entry -> {
            var screen = net.minecraft.client.Minecraft.getInstance().screen;
            return !(screen instanceof me.desht.modularrouters.client.gui.module.ModuleScreen moduleScreen)
                    || moduleScreen.getMenu().containerId != entry.getKey();
        });
        var controls = OPEN.get(rejected.menuId());
        if (controls != null) controls.resync(rejected.values());
    }

    private void resync(TimingSettings serverValues) {
        values = serverValues;
        expected = serverValues;
        mask = 0;
        debounce = 0;
        if (delay != null) {
            // Suppress the field responders so the resync is not re-sent as a fresh edit.
            delay.setResponder(text -> {});
            cooldown.setResponder(text -> {});
            delay.setValue(String.valueOf(serverValues.delay()));
            cooldown.setValue(String.valueOf(serverValues.cooldown()));
            delay.setResponder(text -> edit(TimingEdit.DELAY, delay.getIntValue()));
            cooldown.setResponder(text -> edit(TimingEdit.COOLDOWN, cooldown.getIntValue()));
        }
    }

    void beforeKey(int key) {
        if (key == GLFW.GLFW_KEY_ESCAPE || ClientUtil.isInvKey(key)
                || ModularRoutersClient.keybindConfigure.getKey().getValue() == key) flush();
    }

    boolean contains(double mx, double my) { return visible && mx >= x && mx < x + width && my >= y && my < y + height; }

    void render(GuiGraphics graphics, Font font) {
        if (!visible) return;
        graphics.fill(x, y, x + width, y + height, 0xFF555555);
        graphics.fill(x + 1, y + 1, x + width - 1, y + height - 1, 0xFFC6C6C6);
        graphics.drawString(font, text("delay"), delayLeft, delayTop, 0x404040, false);
        graphics.drawString(font, text("cooldown"), cooldownLeft, cooldownTop, 0x404040, false);
    }

    private static Component text(String key) { return Component.translatable("gui.mr_more_modules.timing." + key); }
}
