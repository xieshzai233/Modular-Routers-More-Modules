package io.github.xieshzai233.routerlogistics.logic;

import static org.junit.jupiter.api.Assertions.*;

import java.nio.charset.StandardCharsets;
import java.util.List;
import org.junit.jupiter.api.Test;

class TankTransportPackagingTest {
    @Test void coreIsNotDeclaredAsARuntimeDependency() throws Exception {
        assertFalse(text("META-INF/neoforge.mods.toml").contains("routerupgradecore"));
    }

    @Test void retiredUpgradeHasNoCraftingRecipe() {
        assertNull(getClass().getResource("/data/mr_more_modules/recipe/chemical_mode_upgrade.json"));
    }

    @Test void eachTransportModuleShipsWithVisualsAndRecipe() throws Exception {
        for (String id : List.of("chemical_module_mk1", "chemical_module_mk2", "chemical_module_mk3",
                "chemical_distribution_module", "fluid_module_mk3")) {
            assertTrue(text("assets/mr_more_modules/models/item/" + id + ".json").contains("mr_more_modules:item/" + id));
            assertNotNull(getClass().getResource("/assets/mr_more_modules/textures/item/" + id + ".png"));
            assertTrue(text("data/mr_more_modules/recipe/" + id + ".json").contains("mr_more_modules:" + id));
        }
    }

    @Test void fluidDistributionKeepsItsIdAfterTheTranslationChange() throws Exception {
        assertTrue(text("assets/mr_more_modules/lang/zh_cn.json").contains("\"item.mr_more_modules.fluid_distribution_module\": \"流体分配模块\""));
    }

    @Test void mekanismIsOptionalAndOnlyChemicalRecipesRequireIt() throws Exception {
        assertTrue(text("META-INF/neoforge.mods.toml").contains("modId=\"mekanism\"\ntype=\"optional\""));
        for (String id : List.of("chemical_module_mk1", "chemical_module_mk2", "chemical_module_mk3",
                "chemical_distribution_module")) {
            String recipe = text("data/mr_more_modules/recipe/" + id + ".json");
            assertTrue(recipe.contains("\"neoforge:conditions\"") && recipe.contains("\"neoforge:mod_loaded\"")
                    && recipe.contains("\"modid\": \"mekanism\""), id);
        }
        for (String id : List.of("fluid_module_mk3", "fluid_distribution_module", "timing_augment")) {
            assertFalse(text("data/mr_more_modules/recipe/" + id + ".json").contains("mekanism"), id);
        }
    }

    private String text(String path) throws Exception {
        try (var source = getClass().getResourceAsStream("/" + path)) {
            assertNotNull(source, path);
            return new String(source.readAllBytes(), StandardCharsets.UTF_8);
        }
    }
}
