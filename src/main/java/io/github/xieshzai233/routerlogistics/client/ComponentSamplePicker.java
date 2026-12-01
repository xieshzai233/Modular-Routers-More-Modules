package io.github.xieshzai233.routerlogistics.client;

import io.github.xieshzai233.routerlogistics.integration.ComponentRule;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.component.DataComponentType;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.NbtOps;
import net.minecraft.nbt.Tag;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.CustomData;

/** Local ghost sample: only the resulting rule goes to the server, never the sampled item. */
final class ComponentSamplePicker {
    record Choice(String id, Tag value, boolean nbt) {}

    private static final String CUSTOM_DATA = "minecraft:custom_data";
    private final LinkedHashSet<Choice> selected = new LinkedHashSet<>();
    ItemStack sample = ItemStack.EMPTY;
    List<Choice> choices = List.of();
    boolean sameItem;

    void setSample(ItemStack stack, HolderLookup.Provider registries) {
        sample = stack.copyWithCount(1);
        selected.clear();
        if (sample.isEmpty()) {
            choices = List.of();
            return;
        }
        List<Choice> available = new ArrayList<>();
        var data = sample.getOrDefault(DataComponents.CUSTOM_DATA, CustomData.EMPTY).copyTag();
        for (String key : data.getAllKeys().stream().sorted().toList()) {
            available.add(new Choice(key, data.get(key), true));
        }
        // A pristine stack has an empty components patch: every visible value comes from the item's defaults.
        // Compare against a pristine reference so a damage value, rename, enchantment or any modded
        // component difference still offers a rule, instead of an empty choice list.
        var pristine = new ItemStack(sample.getItem());
        var patched = sample.getComponentsPatch().entrySet().stream()
                .map(java.util.Map.Entry::getKey).collect(java.util.stream.Collectors.toSet());
        var components = BuiltInRegistries.DATA_COMPONENT_TYPE.stream()
                .filter(type -> type != DataComponents.CUSTOM_DATA)
                .filter(sample::has)
                .filter(type -> patched.contains(type)
                        || !java.util.Objects.equals(encode(sample, type, registries), encode(pristine, type, registries)))
                .sorted(java.util.Comparator.comparing(type -> String.valueOf(BuiltInRegistries.DATA_COMPONENT_TYPE.getKey(type))))
                .toList();
        for (var type : components) {
            var id = BuiltInRegistries.DATA_COMPONENT_TYPE.getKey(type);
            if (id != null) available.add(new Choice(id.toString(), encode(sample, type, registries), false));
        }
        choices = List.copyOf(available);
    }

    private static <T> Tag encode(ItemStack stack, DataComponentType<T> type, HolderLookup.Provider registries) {
        var codec = type.codec();
        T value = stack.get(type);
        if (value == null || codec == null) return null;
        try {
            return codec.encodeStart(registries.createSerializationContext(NbtOps.INSTANCE), value).result().orElse(null);
        } catch (RuntimeException unsupported) {
            return null; // Presence matching is still available for a component without a storable value.
        }
    }

    boolean isSelected(Choice choice) { return selected.contains(choice); }

    void toggle(Choice choice) {
        if (selected.remove(choice)) return;
        if (!choice.nbt || selected.stream().anyMatch(existing -> !existing.nbt)) selected.clear();
        selected.add(choice);
    }

    ComponentRule rule() {
        if (selected.isEmpty()) return null;
        String item = sameItem ? BuiltInRegistries.ITEM.getKey(sample.getItem()).toString() : "";
        var first = selected.getFirst();
        if (!first.nbt) {
            String value = first.value == null ? "" : first.value.toString();
            return new ComponentRule(item, first.id, first.value == null ? ComponentRule.Mode.EXISTS : ComponentRule.Mode.EQUALS, value);
        }
        var fragment = new CompoundTag();
        for (var entry : selected) fragment.put(entry.id, entry.value.copy());
        return new ComponentRule(item, CUSTOM_DATA, ComponentRule.Mode.CONTAINS, fragment.toString());
    }
}
