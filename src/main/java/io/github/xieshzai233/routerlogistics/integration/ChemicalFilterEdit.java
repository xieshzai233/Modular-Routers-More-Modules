package io.github.xieshzai233.routerlogistics.integration;

import java.util.Optional;

import io.github.xieshzai233.routerlogistics.RouterLogistics;
import io.github.xieshzai233.routerlogistics.logic.Quarantine;
import me.desht.modularrouters.container.FilterSlot;
import me.desht.modularrouters.container.ModuleMenu;
import me.desht.modularrouters.container.handler.BaseModuleHandler.ModuleFilterHandler;
import me.desht.modularrouters.logic.filter.Filter;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.chat.Component;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ItemStack;
import net.neoforged.fml.ModList;
import net.neoforged.neoforge.network.event.RegisterPayloadHandlersEvent;
import net.neoforged.neoforge.network.handling.IPayloadContext;

/** A ghost edit sends a chemical identity (JEI) or samples the real server cursor; never receives an item stack. */
public record ChemicalFilterEdit(int menuId, int slot, Optional<ResourceLocation> ingredient) implements CustomPacketPayload {
    private static final Type<ChemicalFilterEdit> TYPE = new Type<>(ResourceLocation.fromNamespaceAndPath(RouterLogistics.ID, "chemical_filter"));
    private static final StreamCodec<RegistryFriendlyByteBuf, ChemicalFilterEdit> CODEC = StreamCodec.composite(
            ByteBufCodecs.VAR_INT, ChemicalFilterEdit::menuId, ByteBufCodecs.VAR_INT, ChemicalFilterEdit::slot,
            ByteBufCodecs.optional(ResourceLocation.STREAM_CODEC), ChemicalFilterEdit::ingredient, ChemicalFilterEdit::new);

    @Override public Type<ChemicalFilterEdit> type() { return TYPE; }

    public static void register(RegisterPayloadHandlersEvent event) {
        if (ModList.get().isLoaded("mekanism")) event.registrar("1").playToServer(TYPE, CODEC,
                (edit, context) -> context.enqueueWork(() -> edit.apply(context)));
    }

    private void apply(IPayloadContext context) {
        var player = context.player();
        if (!(player.containerMenu instanceof ModuleMenu menu) || menu.containerId != menuId || !menu.stillValid(player)
                || slot < 0 || slot >= Filter.FILTER_SIZE || slot >= menu.slots.size()
                || !(menu.getSlot(slot) instanceof FilterSlot filterSlot)
                || !(filterSlot.getItemHandler() instanceof ModuleFilterHandler handler)) return;
        var router = menu.getRouter();
        var locator = menu.getLocator();
        if (router == null) {
            if (locator.hand() == null) return;
        } else {
            var pos = router.getBlockPos();
            if (router.getLevel() != player.level() || !player.level().isLoaded(pos) || !router.isPermitted(player)
                    || locator.getRouter(player.level()).orElse(null) != router
                    || player.distanceToSqr(pos.getX() + .5, pos.getY() + .5, pos.getZ() + .5) > 64) return;
        }
        var module = locator.getModuleStack(player);
        if (!(module.getItem() instanceof ChemicalModuleOptions) || module != handler.getHolderStack()) return;
        ItemStack cursor = menu.getCarried();
        ItemStack sample = ItemStack.EMPTY;
        if (ingredient.isPresent() || !cursor.isEmpty()) {
            boolean radiationSafety = LogisticsAugments.RadiationSafety.isInstalled(module);
            ResourceLocation chemical = ingredient.orElseGet(() -> ChemicalFilterSamples.idFromContainer(cursor, radiationSafety));
            if (chemical != null) sample = ChemicalFilterSamples.dropper(chemical, radiationSafety);
            if (sample.isEmpty()) {
                player.displayClientMessage(Component.translatable("gui.mr_more_modules.chemical_filter.invalid"), true);
                return;
            }
        }
        filterSlot.set(sample);
        if (SettingsStore.quarantine(module, null).reason() == Quarantine.Reason.TARGET_UNREADABLE) {
            SettingsStore.storeQuarantine(module, null, Quarantine.CLEAR);
        }
        if (router != null) router.setChanged();
        else player.getInventory().setChanged();
        menu.broadcastChanges();
    }
}
