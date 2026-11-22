package io.github.xieshzai233.routerlogistics.logic;

import java.util.LinkedHashSet;
import java.util.Set;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.StringTag;
import net.minecraft.nbt.Tag;
import net.minecraft.resources.ResourceLocation;

/** Registry-ID allow/deny list independent of item filters and of the chemical's amount. */
final class ChemicalFilter {
    static final int MAX_ENTRIES = 64;
    private final Set<ResourceLocation> entries = new LinkedHashSet<>();
    private boolean blacklist = true;

    boolean accepts(ResourceLocation id) { return id != null && entries.contains(id) != blacklist; }

    boolean configure(boolean denyListed, ResourceLocation id, boolean add) {
        if (id == null) entries.clear();
        else if (add) {
            if (entries.size() >= MAX_ENTRIES && !entries.contains(id)) return false;
            entries.add(id);
        } else entries.remove(id);
        blacklist = denyListed;
        return true;
    }

    CompoundTag save() {
        var tag = new CompoundTag();
        var items = new ListTag();
        entries.forEach(id -> items.add(StringTag.valueOf(id.toString())));
        tag.put("ids", items);
        tag.putBoolean("blacklist", blacklist);
        return tag;
    }

    static ChemicalFilter load(CompoundTag tag) {
        var result = new ChemicalFilter();
        result.blacklist = !tag.contains("blacklist") || tag.getBoolean("blacklist");
        var items = tag.getList("ids", Tag.TAG_STRING);
        for (int i = 0; i < Math.min(MAX_ENTRIES, items.size()); i++) {
            var id = ResourceLocation.tryParse(items.getString(i));
            if (id != null) result.entries.add(id);
        }
        return result;
    }
}
