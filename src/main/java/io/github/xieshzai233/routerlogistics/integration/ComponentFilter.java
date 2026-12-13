package io.github.xieshzai233.routerlogistics.integration;

import java.util.List;
import me.desht.modularrouters.api.matching.IItemMatcher;
import me.desht.modularrouters.api.matching.IModuleFlags;
import net.minecraft.core.HolderLookup;
import me.desht.modularrouters.container.AbstractSmartFilterMenu;
import me.desht.modularrouters.core.ModItems;
import me.desht.modularrouters.item.smartfilter.SmartFilterItem;
import me.desht.modularrouters.util.MFLocator;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.item.ItemStack;

/** Independent stock smart filter: the host owns whitelist/blacklist and all/any semantics. */
public final class ComponentFilter extends SmartFilterItem {
    public ComponentFilter() { super(ModItems.defaultProps().stacksTo(1)); }

    @Override public AbstractSmartFilterMenu createMenu(int id, Inventory inventory, MFLocator locator) {
        return ComponentFilterMenu.canOpen(inventory.player, locator) ? new ComponentFilterMenu(id, inventory, locator) : null;
    }

    @Override public IItemMatcher compile(ItemStack filter, ItemStack module) {
        if (ComponentSampleMatch.hasSample(filter)) {
            var match = ComponentSampleMatch.read(filter).compile(filter);
            return new IItemMatcher() {
                @Override public boolean matchItem(ItemStack stack, IModuleFlags flags, HolderLookup.Provider access) {
                    return !stack.isEmpty() && match.test(stack);
                }
            };
        }
        return ComponentRule.compile(ComponentRule.read(filter));
    }

    @Override public int getSize(ItemStack filter) {
        return ComponentSampleMatch.hasSample(filter) || ComponentRule.read(filter) != null ? 1 : 0;
    }

    @Override protected void addExtraInformation(ItemStack stack, List<Component> lines) {
        if (ComponentSampleMatch.hasSample(stack)) {
            var match = ComponentSampleMatch.read(stack);
            lines.add(Component.translatable("gui.mr_more_modules.component_filter.sample_info",
                    ComponentSampleMatch.sample(stack).getHoverName(),
                    Component.translatable("gui.mr_more_modules.component_filter.nbt_mode." + match.nbtMode().getSerializedName()),
                    onOff(match.matchDurability()), onOff(match.matchComponents())));
            return;
        }
        var rule = ComponentRule.read(stack);
        addCountInfo(lines, getSize(stack));
        if (rule != null) {
            lines.add(Component.translatable("gui.mr_more_modules.component_filter.mode." + rule.mode().getSerializedName())
                    .append(": ").append(rule.component()));
            if (!rule.item().isEmpty()) lines.add(Component.literal(rule.item()));
        }
    }

    private static Component onOff(boolean value) {
        return Component.translatable("gui.mr_more_modules.component_filter." + (value ? "on" : "off"));
    }
}
