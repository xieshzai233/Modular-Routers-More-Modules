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
            Map.entry("source_module", "modules"),
            Map.entry("component_filter", "filters"),
            Map.entry("timing_augment", "augments"),
            Map.entry("chemical_transfer_augment", "augments"),
            Map.entry("radiation_safety_augment", "augments"),
            Map.entry("chemical_transfer_upgrade", "upgrades"));

    @Test void everyItemHasModelRecipeAndBothLanguages() throws Exception {
        for (var entry : ITEMS.entrySet()) {
            String id = entry.getKey();
            String model = text("assets/mr_more_modules/models/item/" + id + ".json");
            assertTrue(model.contains("mr_more_modules:item/"), id);
            String recipe = text("data/mr_more_modules/recipe/" + id + ".json");
            if (List.of("chemical_module_mk2", "chemical_module_mk3", "chemical_distribution_module").contains(id)) {
                assertTrue(recipe.contains("\"type\": \"mr_more_modules:chemical_tier\""), id);
            } else assertTrue(recipe.contains("mr_more_modules:" + id), id);
            for (String lang : List.of("en_us", "zh_cn")) {
                assertTrue(text("assets/mr_more_modules/lang/" + lang + ".json").contains("item.mr_more_modules." + id), id);
            }
        }
    }

    @Test void stateSensitiveRecipesUseGuardedSerializers() throws Exception {
        assertTrue(text("data/modularrouters/recipe/reset_module.json")
                .contains("\"type\": \"mr_more_modules:safe_module_reset\""));
        for (String id : List.of("chemical_module_mk2", "chemical_module_mk3", "chemical_distribution_module")) {
            assertTrue(text("data/mr_more_modules/recipe/" + id + ".json")
                    .contains("\"type\": \"mr_more_modules:chemical_tier\""), id);
        }
    }

    @Test void everyManualEntryMatchesAnItemAndItsRecipe() throws Exception {
        for (var entry : ITEMS.entrySet()) {
            String id = entry.getKey();
            String folder = entry.getValue();
            for (String lang : List.of("en_us", "zh_cn")) {
                String path = "assets/modularrouters/patchouli_books/book/" + lang + "/entries/" + folder + "/mr_more_modules/" + id + ".json";
                String book = text(path);
                assertTrue(book.contains("\"category\": \"modularrouters:" + folder + "\""), path);
                assertTrue(book.contains("\"icon\": \"mr_more_modules:" + id + "\""), path);
                assertTrue(book.contains("\"recipe\": \"mr_more_modules:" + id + "\""), path);
            }
        }
    }

    @Test void chemicalEntriesAreHiddenWithoutMekanism() throws Exception {
        for (String id : List.of("chemical_module_mk1", "chemical_module_mk2", "chemical_module_mk3",
                "chemical_distribution_module", "chemical_transfer_augment", "chemical_transfer_upgrade",
                "radiation_safety_augment")) {
            String folder = ITEMS.get(id);
            for (String lang : List.of("en_us", "zh_cn")) {
                String path = "assets/modularrouters/patchouli_books/book/" + lang + "/entries/" + folder + "/mr_more_modules/" + id + ".json";
                assertTrue(text(path).contains("\"flag\": \"mod:mekanism\""), path);
            }
        }
    }

    @Test void radiationSafetyAugmentUsesTheLeadRecipeAndApprovedTextureDimensions() throws Exception {
        String id = "radiation_safety_augment";
        var recipe = com.google.gson.JsonParser.parseString(text("data/mr_more_modules/recipe/" + id + ".json")).getAsJsonObject();
        assertEquals("minecraft:crafting_shapeless", recipe.get("type").getAsString());
        var gate = recipe.getAsJsonArray("neoforge:conditions").get(0).getAsJsonObject();
        assertEquals("neoforge:mod_loaded", gate.get("type").getAsString());
        assertEquals("mekanism", gate.get("modid").getAsString());
        var ingredients = recipe.getAsJsonArray("ingredients");
        assertEquals(3, ingredients.size());
        assertEquals("mr_more_modules:chemical_transfer_augment", ingredients.get(0).getAsJsonObject().get("item").getAsString());
        assertEquals("c:ingots/lead", ingredients.get(1).getAsJsonObject().get("tag").getAsString());
        assertEquals(ingredients.get(1), ingredients.get(2));
        try (InputStream in = stream("assets/mr_more_modules/textures/item/" + id + ".png")) {
            var image = ImageIO.read(in);
            assertNotNull(image, id);
            assertEquals(32, image.getWidth(), id);
            assertEquals(32, image.getHeight(), id);
        }
    }

    @Test void basePlatesAreThirtyTwoPixels() throws Exception {
        for (String plate : List.of("module_plate_32", "augment_plate_32", "upgrade_plate_32")) {
            try (InputStream in = stream("assets/mr_more_modules/textures/item/base/" + plate + ".png")) {
                var image = ImageIO.read(in);
                assertNotNull(image, plate);
                assertEquals(32, image.getWidth(), plate);
                assertEquals(32, image.getHeight(), plate);
            }
        }
    }

    @Test void distributorsHaveDistinctInputAndOutputArtworkOnTheSamePlate() throws Exception {
        for (String id : List.of("chemical_distribution_module", "fluid_distribution_module")) {
            String models = "assets/mr_more_modules/models/item/";
            String textures = "assets/mr_more_modules/textures/item/";
            var output = com.google.gson.JsonParser.parseString(text(models + id + ".json")).getAsJsonObject();
            var input = com.google.gson.JsonParser.parseString(text(models + id + "_pull.json")).getAsJsonObject();
            var override = output.getAsJsonArray("overrides").get(0).getAsJsonObject();
            assertEquals(1f, override.getAsJsonObject("predicate").get("mr_more_modules:distribution_input").getAsFloat());
            assertEquals("mr_more_modules:item/" + id + "_pull", override.get("model").getAsString());
            var outgoing = output.getAsJsonObject("textures");
            var incoming = input.getAsJsonObject("textures");
            for (String layer : List.of("layer0", "layer1")) assertEquals(outgoing.get(layer), incoming.get(layer));
            assertEquals("mr_more_modules:item/" + id, outgoing.get("layer2").getAsString());
            assertEquals("mr_more_modules:item/" + id + "_pull", incoming.get("layer2").getAsString());
            try (InputStream outPng = stream(textures + id + ".png"); InputStream inPng = stream(textures + id + "_pull.png")) {
                var outImage = ImageIO.read(outPng);
                var inImage = ImageIO.read(inPng);
                assertNotNull(outImage, id);
                assertNotNull(inImage, id);
                assertEquals(32, outImage.getWidth(), id);
                assertEquals(32, outImage.getHeight(), id);
                assertEquals(32, inImage.getWidth(), id);
                assertEquals(32, inImage.getHeight(), id);
                int differences = 0;
                for (int y = 0; y < 32; y++) {
                    for (int x = 0; x < 32; x++) {
                        if (outImage.getRGB(x, y) == inImage.getRGB(x, y)) continue;
                        assertTrue(x < 10 || x >= 22, id + " changed the central subject");
                        differences++;
                    }
                }
                assertTrue(differences > 0, id + " has identical mode artwork");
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
