package io.github.xieshzai233.routerlogistics.integration;

import io.github.xieshzai233.routerlogistics.logic.ChemicalRadiationPolicy;
import io.github.xieshzai233.routerlogistics.logic.TransferProbe;
import mekanism.api.MekanismAPI;
import mekanism.api.chemical.ChemicalStack;
import mekanism.common.registries.MekanismItems;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ItemStack;

/** Translates a chemical ID into a ghost slot display, never a player inventory item. */
public final class ChemicalFilterSamples {
    private ChemicalFilterSamples() {}

    public static ResourceLocation idFromContainer(ItemStack sample, boolean radiationSafety) {
        return sampleId(ChemicalModule.chemicalFrom(sample), radiationSafety);
    }

    public static ResourceLocation sampleId(ChemicalStack sample, boolean radiationSafety) {
        return sample == null || sample.isEmpty()
                || !ChemicalRadiationPolicy.allowsRadioactivity(sample.isRadioactive(), radiationSafety)
                ? null : sample.getTypeRegistryName();
    }

    static ItemStack dropper(ResourceLocation id, boolean radiationSafety) {
        var registry = MekanismAPI.CHEMICAL_REGISTRY;
        return registry.getHolder(id).map(holder -> {
            var sample = new ChemicalStack(holder, 1);
            if (sampleId(sample, radiationSafety) == null) return ItemStack.EMPTY;
            return TransferProbe.read(TransferProbe.Op.CHEMICAL_FILTER_DROPPER, () -> {
                var dropper = MekanismItems.GAUGE_DROPPER.asStack();
                var handler = ChemicalTankSlot.onCopy(dropper);
                if (handler == null || handler.getChemicalTanks() != 1) return ItemStack.EMPTY;
                long capacity = handler.getChemicalTankCapacity(0);
                if (capacity <= 0) return ItemStack.EMPTY;
                handler.setChemicalInTank(0, sample.copyWithAmount(Math.max(1, capacity / 2)));
                return ChemicalStack.isSameChemical(sample, handler.getChemicalInTank(0)) ? dropper : ItemStack.EMPTY;
            }, ItemStack.EMPTY);
        }).orElse(ItemStack.EMPTY);
    }
}
