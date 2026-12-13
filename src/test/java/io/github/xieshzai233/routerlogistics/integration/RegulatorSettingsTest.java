package io.github.xieshzai233.routerlogistics.integration;

import com.mojang.serialization.JsonOps;
import net.minecraft.resources.ResourceLocation;
import org.junit.jupiter.api.Test;

import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;

class RegulatorSettingsTest {
    private static final ResourceLocation IRON = ResourceLocation.parse("minecraft:iron_ingot");
    private static final ResourceLocation GOLD = ResourceLocation.parse("minecraft:gold_ingot");
    private static final StockLimits CUSTOM = new StockLimits(8, 32, false);

    @Test void sharedModeIgnoresOverridesWithoutErasingThem() {
        var settings = new RegulatorSettings(false, StockLimits.DEFAULT, Map.of(IRON, CUSTOM));
        assertEquals(StockLimits.DEFAULT, settings.forItem(IRON));
        assertEquals(CUSTOM, settings.overrides().get(IRON));
    }

    @Test void overridesAndFallbackSurviveSaveAndReopen() {
        var settings = new RegulatorSettings(true, StockLimits.DEFAULT, Map.of(IRON, CUSTOM));
        var json = RegulatorSettings.CODEC.encodeStart(JsonOps.INSTANCE, settings).getOrThrow();
        var restored = RegulatorSettings.CODEC.parse(JsonOps.INSTANCE, json).getOrThrow();
        assertEquals(settings, restored);
        assertEquals(CUSTOM, restored.forItem(IRON));
        assertEquals(StockLimits.DEFAULT, restored.forItem(GOLD));
    }
}
