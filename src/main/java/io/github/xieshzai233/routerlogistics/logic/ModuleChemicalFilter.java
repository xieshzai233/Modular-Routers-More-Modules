package io.github.xieshzai233.routerlogistics.logic;

import java.util.ArrayList;
import java.util.Collection;
import java.util.function.Predicate;

import com.yuuhamu.routerupgradecore.api.ModuleKind;
import me.desht.modularrouters.container.handler.BaseModuleHandler.ModuleFilterHandler;
import me.desht.modularrouters.core.ModDataComponents;
import me.desht.modularrouters.core.ModItems;
import me.desht.modularrouters.item.module.ModuleItem;
import me.desht.modularrouters.logic.compiled.CompiledModule;
import me.desht.modularrouters.logic.filter.Filter;
import me.desht.modularrouters.logic.settings.ModuleFlags;
import me.desht.modularrouters.logic.settings.ModuleSettings;
import mekanism.api.MekanismAPI;
import mekanism.api.chemical.ChemicalStack;
import net.minecraft.core.component.DataComponents;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.component.CustomData;
import net.minecraft.world.item.component.ItemContainerContents;

/** Uses MR's existing ghost-slot filter matcher, so rules follow the physical module stack. */
public final class ModuleChemicalFilter {
    public static final int MAX_CHEMICALS = Filter.FILTER_SIZE - 1;
    private static final String KEY = "routerlogistics_chemical_filter";
    private static final String ALLOW = "mode:allow";
    private static final String DENY = "mode:deny";
    private static final String PROBE = "reserved:never";
    private static final ModuleFlags PRECISE = new ModuleFlags(true, true, true, false, false);

    private ModuleChemicalFilter() {}

    public static boolean configure(ItemStack module, Boolean blacklist, Collection<ResourceLocation> ids) {
        if (!isBaseTransferModule(module) || ids.size() > MAX_CHEMICALS) return false;
        // Never silently replace an existing non-chemical filter.
        var handler = new ModuleFilterHandler(module.copy(), null);
        for (int slot = 0; slot < handler.getSlots(); slot++) {
            ItemStack entry = handler.getStackInSlot(slot);
            if (!entry.isEmpty() && (!entry.is(Items.PAPER)
                    || !entry.getOrDefault(DataComponents.CUSTOM_DATA, CustomData.EMPTY).copyTag().contains(KEY))) return false;
        }
        var entries = new ArrayList<ItemStack>();
        if (blacklist != null) {
            entries.add(marker(blacklist ? DENY : ALLOW, Component.translatable(blacklist
                    ? "gui.routerlogistics.module_filter_deny" : "gui.routerlogistics.module_filter_allow")));
            for (var id : ids) entries.add(chemicalMarker(id));
        }
        var settings = ModuleItem.getCommonSettings(module);
        var data = module.getOrDefault(DataComponents.CUSTOM_DATA, CustomData.EMPTY).copyTag();
        String original = KEY + "_original_flags";
        if (blacklist == null && !data.contains(original)) return entries.isEmpty() && !hasEntries(handler);
        ModuleFlags nextFlags;
        if (blacklist == null) {
            int packed = data.getInt(original);
            nextFlags = new ModuleFlags((packed & 1) != 0, (packed & 2) != 0, (packed & 4) != 0,
                    (packed & 8) != 0, (packed & 16) != 0);
            data.remove(original);
        } else {
            if (!data.contains(original)) {
                var flags = settings.flags();
                data.putInt(original, (flags.whiteList() ? 1 : 0) | (flags.matchDamage() ? 2 : 0)
                        | (flags.matchComponents() ? 4 : 0) | (flags.matchItemTags() ? 8 : 0)
                        | (flags.matchAllItems() ? 16 : 0));
            }
            nextFlags = PRECISE;
        }
        module.set(DataComponents.CUSTOM_DATA, CustomData.of(data));
        module.set(ModDataComponents.FILTER.get(), ItemContainerContents.fromItems(entries));
        module.set(ModDataComponents.COMMON_MODULE_SETTINGS.get(), new ModuleSettings(
                nextFlags, settings.facing(), settings.termination(), settings.redstoneBehaviour(), settings.regulatorAmount()));
        return true;
    }

    private static boolean hasEntries(ModuleFilterHandler handler) {
        for (int slot = 0; slot < handler.getSlots(); slot++) {
            if (!handler.getStackInSlot(slot).isEmpty()) return true;
        }
        return false;
    }

    static Predicate<ChemicalStack> compile(CompiledModule module) {
        var filter = module.getFilter();
        if (filter.isEmpty()) return stack -> true;
        var flags = filter.getFlags();
        if (!PRECISE.equals(flags) || module.getAugmentCount(ModItems.FILTER_ROUND_ROBIN_AUGMENT) != 0
                || filter.test(marker(PROBE, Component.empty()))) return stack -> false;
        boolean allow = filter.test(marker(ALLOW, Component.translatable("gui.routerlogistics.module_filter_allow")));
        boolean deny = filter.test(marker(DENY, Component.translatable("gui.routerlogistics.module_filter_deny")));
        if (allow == deny) return stack -> false;
        return stack -> {
            var id = MekanismAPI.CHEMICAL_REGISTRY.getKey(stack.getChemical());
            return id != null && filter.test(chemicalMarker(id)) == allow;
        };
    }

    private static ItemStack chemicalMarker(ResourceLocation id) {
        return marker("chemical|" + id, Component.literal(id.toString()));
    }

    private static ItemStack marker(String value, Component name) {
        var stack = new ItemStack(Items.PAPER);
        var tag = new CompoundTag();
        tag.putString(KEY, value);
        stack.set(DataComponents.CUSTOM_DATA, CustomData.of(tag));
        stack.set(DataComponents.CUSTOM_NAME, name);
        return stack;
    }

    private static boolean isBaseTransferModule(ItemStack stack) {
        return stack.is(ModItems.PULLER_MODULE_1.get()) || stack.is(ModItems.PULLER_MODULE_2.get())
                || stack.is(ModItems.SENDER_MODULE_1.get()) || stack.is(ModItems.SENDER_MODULE_2.get())
                || stack.is(ModItems.SENDER_MODULE_3.get()) || stack.is(ModItems.DISTRIBUTOR_MODULE.get())
                || stack.is(ModItems.VOID_MODULE.get());
    }
}
