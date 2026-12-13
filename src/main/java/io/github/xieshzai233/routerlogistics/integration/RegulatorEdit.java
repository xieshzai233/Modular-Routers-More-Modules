package io.github.xieshzai233.routerlogistics.integration;

import io.github.xieshzai233.routerlogistics.RouterLogistics;
import me.desht.modularrouters.block.tile.ModularRouterBlockEntity;
import me.desht.modularrouters.container.ModuleMenu;
import me.desht.modularrouters.core.ModMenuTypes;
import me.desht.modularrouters.item.augment.AugmentItem.AugmentCounter;
import me.desht.modularrouters.item.module.ModuleItem;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.network.event.RegisterPayloadHandlersEvent;
import net.neoforged.neoforge.network.handling.IPayloadContext;

import java.util.HashSet;

/** -2 edits common settings. -1 enables individual mode without editing a slot. */
public record RegulatorEdit(int menuId, int slot, ResourceLocation item, int low, int high, boolean exact)
        implements CustomPacketPayload {
    private static final Type<RegulatorEdit> TYPE = new Type<>(ResourceLocation.fromNamespaceAndPath(
            RouterLogistics.ID, "regulator_edit"));
    private static final StreamCodec<RegistryFriendlyByteBuf, RegulatorEdit> CODEC = StreamCodec.composite(
            ByteBufCodecs.VAR_INT, RegulatorEdit::menuId, ByteBufCodecs.VAR_INT, RegulatorEdit::slot,
            ResourceLocation.STREAM_CODEC, RegulatorEdit::item, ByteBufCodecs.VAR_INT, RegulatorEdit::low,
            ByteBufCodecs.VAR_INT, RegulatorEdit::high, ByteBufCodecs.BOOL, RegulatorEdit::exact, RegulatorEdit::new);

    @Override public Type<RegulatorEdit> type() { return TYPE; }

    public static void register(RegisterPayloadHandlersEvent event) {
        event.registrar("1").playToServer(TYPE, CODEC, (edit, ctx) -> ctx.enqueueWork(() -> edit.apply(ctx)));
    }

    private void apply(IPayloadContext context) {
        if (slot < -2 || slot >= ModuleMenu.AUGMENT_START || low < 0 || high > StockLimits.MAX || low > high) return;
        var player = context.player();
        if (!(player.containerMenu instanceof ModuleMenu menu) || menu.containerId != menuId
                || menu.getType() != ModMenuTypes.BASE_MODULE_MENU.get() || !menu.stillValid(player)) return;
        var router = menu.getRouter();
        if (router == null && menu.getLocator().hand() == null) return;
        if (router != null && (router.getLevel() != player.level() || !player.level().isLoaded(router.getBlockPos())
                || menu.getLocator().getRouter(player.level()).orElse(null) != router || !router.isPermitted(player)
                || player.distanceToSqr(router.getBlockPos().getCenter()) > 64)) return;
        var stack = menu.getLocator().getModuleStack(player);
        var augment = RouterLogistics.ADVANCED_REGULATOR.get();
        if (!(stack.getItem() instanceof ModuleItem module) || augment.getMaxAugments(module) == 0
                || new AugmentCounter(stack).getAugmentCount(augment) == 0) return;
        var sample = slot < 0 ? ItemStack.EMPTY : menu.getSlot(slot).getItem();
        if (slot >= 0 && (sample.isEmpty() || !item.equals(RegulatorSettings.key(sample)))) return;
        var next = RegulatorSettings.read(stack).change(slot != -2, sample, new StockLimits(low, high, exact));
        var active = new HashSet<ResourceLocation>();
        for (int i = 0; i < ModuleMenu.AUGMENT_START; i++) active.add(RegulatorSettings.key(menu.getSlot(i).getItem()));
        var overrides = new java.util.HashMap<>(next.overrides());
        overrides.keySet().retainAll(active);
        new RegulatorSettings(next.individual(), next.common(), overrides).save(stack);
        if (router != null) {
            router.recompileNeeded(ModularRouterBlockEntity.RecompileFlag.MODULES);
            router.setChanged();
        } else player.getInventory().setChanged();
    }
}
