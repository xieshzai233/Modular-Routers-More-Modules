package io.github.xieshzai233.routerlogistics.integration;

import java.util.List;
import java.util.function.Supplier;

import net.minecraft.world.item.Item;
import net.neoforged.neoforge.registries.DeferredRegister;

/** Call only after confirming that Mekanism is present. */
public final class MekanismIntegration {
    private MekanismIntegration() {}

    public static List<Supplier<? extends Item>> registerModules(DeferredRegister.Items items) {
        return List.of(
                items.register("chemical_module_mk1", ChemicalModule::adjacent),
                items.register("chemical_module_mk2", () -> new ChemicalModule.Ranged(ChemicalModule.Variant.REMOTE)),
                items.register("chemical_module_mk3", () -> new ChemicalModule.Bound(ChemicalModule.Variant.CROSS_DIMENSION)),
                items.register("chemical_distribution_module", () -> new ChemicalModule.Ranged(ChemicalModule.Variant.DISTRIBUTION)));
    }
}
