package io.github.xieshzai233.routerlogistics.integration;

import java.util.function.Supplier;
import net.minecraft.world.item.Item;
import net.neoforged.neoforge.registries.DeferredRegister;

/** Only entered when the optional mod is loaded. */
public final class ArsNouveauIntegration {
    private ArsNouveauIntegration() {}

    public static Supplier<? extends Item> register(DeferredRegister.Items items) {
        return items.register("source_module", SourceModule::new);
    }
}
