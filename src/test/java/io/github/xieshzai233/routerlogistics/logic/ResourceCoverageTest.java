package io.github.xieshzai233.routerlogistics.logic;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Map;
import javax.imageio.ImageIO;
import org.junit.jupiter.api.Test;

/** Every shipped item needs a model, a recipe, both language keys and a book entry in the MR manual. */
class ResourceCoverageTest {
    private static final Map<String, String> ITEMS = Map.ofEntries(
            Map.entry("fluid_distribution_module", "modules"),
            Map.entry("fluid_module_mk3", "modules"),
            Map.entry("chemical_module_mk1", "modules"),
            Map.entry("chemical_module_mk2", "modules"),
            Map.entry("chemical_module_mk3", "modules"),
            Map.entry("chemical_distribution_module", "modules"),
            Map.entry("player_power_module_mk1", "modules"),
            Map.entry("player_power_module_mk2", "modules"),
            Map.entry("timing_augment", "augments"),
            Map.entry("chemical_transfer_augment", "augments"),
            Map.entry("chemical_transfer_upgrade", "upgrades"));

    @Test void everyItemHasModelRecipeAndBothLanguages() throws Exception {
        for (var entry : ITEMS.entrySet()) {
            String id = entry.getKey();
            String model = text("assets/routerlogistics/models/item/" + id + ".json");
            assertTrue(model.contains("routerlogistics:item/"), id);
            String recipe = text("data/routerlogistics/recipe/" + id + ".json");
            if (List.of("chemical_module_mk2", "chemical_module_mk3", "chemical_distribution_module").contains(id)) {
                assertTrue(recipe.contains("\"type\": \"routerlogistics:chemical_tier\""), id);
            } else assertTrue(recipe.contains("routerlogistics:" + id), id);
            for (String lang : List.of("en_us", "zh_cn")) {
                assertTrue(text("assets/routerlogistics/lang/" + lang + ".json").contains("item.routerlogistics." + id), id);
            }
        }
    }

    @Test void stateSensitiveRecipesUseGuardedSerializers() throws Exception {
        assertTrue(text("data/modularrouters/recipe/reset_module.json")
                .contains("\"type\": \"routerlogistics:safe_module_reset\""));
        for (String id : List.of("chemical_module_mk2", "chemical_module_mk3", "chemical_distribution_module")) {
            assertTrue(text("data/routerlogistics/recipe/" + id + ".json")
                    .contains("\"type\": \"routerlogistics:chemical_tier\""), id);
        }
    }

    @Test void everyManualEntryMatchesAnItemAndItsRecipe() throws Exception {
        for (var entry : ITEMS.entrySet()) {
            String id = entry.getKey();
            String folder = entry.getValue();
            for (String lang : List.of("en_us", "zh_cn")) {
                String path = "assets/modularrouters/patchouli_books/book/" + lang + "/entries/" + folder + "/routerlogistics/" + id + ".json";
                String book = text(path);
                assertTrue(book.contains("\"category\": \"modularrouters:" + folder + "\""), path);
                assertTrue(book.contains("\"icon\": \"routerlogistics:" + id + "\""), path);
                assertTrue(book.contains("\"recipe\": \"routerlogistics:" + id + "\""), path);
            }
        }
    }

    @Test void chemicalEntriesAreHiddenWithoutMekanism() throws Exception {
        for (String id : List.of("chemical_module_mk1", "chemical_module_mk2", "chemical_module_mk3",
                "chemical_distribution_module", "chemical_transfer_augment", "chemical_transfer_upgrade")) {
            String folder = id.contains("augment") || id.contains("upgrade") ? (id.endsWith("upgrade") ? "upgrades" : "augments") : "modules";
            String path = "assets/modularrouters/patchouli_books/book/en_us/entries/" + folder + "/routerlogistics/" + id + ".json";
            assertTrue(text(path).contains("\"flag\": \"mod:mekanism\""), path);
        }
    }

    @Test void basePlatesAreThirtyTwoPixels() throws Exception {
        for (String plate : List.of("module_plate_32", "augment_plate_32", "upgrade_plate_32")) {
            try (InputStream in = stream("assets/routerlogistics/textures/item/base/" + plate + ".png")) {
                var image = ImageIO.read(in);
                assertNotNull(image, plate);
                assertEquals(32, image.getWidth(), plate);
                assertEquals(32, image.getHeight(), plate);
            }
        }
    }

    private String text(String path) throws Exception {
        try (InputStream in = stream(path)) {
            return new String(in.readAllBytes(), StandardCharsets.UTF_8);
        }
    }

    private InputStream stream(String path) {
        InputStream in = getClass().getClassLoader().getResourceAsStream(path);
        assertNotNull(in, path);
        return in;
    }
}
