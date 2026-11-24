package io.github.xieshzai233.routerlogistics.integration;

import io.github.xieshzai233.routerlogistics.RouterLogistics;
import me.desht.modularrouters.container.ModuleMenu;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import net.neoforged.neoforge.network.event.RegisterPayloadHandlersEvent;
import net.neoforged.neoforge.network.handling.IPayloadContext;

/** Edits exactly one switch on the server-open module, without accepting a client-supplied locator. */
public record PlayerPowerEdit(int menuId, int section, boolean enabled) implements CustomPacketPayload {
    private static final Type<PlayerPowerEdit> TYPE = new Type<>(ResourceLocation.fromNamespaceAndPath(RouterLogistics.ID, "player_power_edit"));
    private static final StreamCodec<RegistryFriendlyByteBuf, PlayerPowerEdit> CODEC = StreamCodec.composite(
            ByteBufCodecs.VAR_INT, PlayerPowerEdit::menuId, ByteBufCodecs.VAR_INT, PlayerPowerEdit::section,
            ByteBufCodecs.BOOL, PlayerPowerEdit::enabled, PlayerPowerEdit::new);

    @Override public Type<PlayerPowerEdit> type() { return TYPE; }

    public static void register(RegisterPayloadHandlersEvent event) {
        event.registrar("1").playToServer(TYPE, CODEC, (edit, context) -> context.enqueueWork(() -> edit.apply(context)));
    }

    private void apply(IPayloadContext context) {
        if (!validSection(section, PlayerPowerSettings.hasCurios())) return;
        var player = context.player();
        if (!(player.containerMenu instanceof ModuleMenu menu) || menu.containerId != menuId
                || menu.getType() != RouterLogistics.PLAYER_POWER_MENU.get() || !menu.stillValid(player)) return;
        var locator = menu.getLocator();
        var router = menu.getRouter();
        if (router == null) {
            if (locator.hand() == null) return;
        } else {
            var pos = router.getBlockPos();
            if (router.getLevel() != player.level() || !player.level().isLoaded(pos)
                    || locator.getRouter(player.level()).orElse(null) != router || !router.isPermitted(player)
                    || player.distanceToSqr(pos.getX() + .5, pos.getY() + .5, pos.getZ() + .5) > 64) return;
        }
        var stack = locator.getModuleStack(player);
        if (!(stack.getItem() instanceof PlayerPowerModule)) return;
        PlayerPowerSettings.set(stack, section, enabled);
        if (router != null) router.setChanged();
        else player.getInventory().setChanged();
    }

    static boolean validSection(int section, boolean hasCurios) {
        return section == PlayerPowerSettings.HOTBAR || section == PlayerPowerSettings.EQUIPMENT
                || section == PlayerPowerSettings.BACKPACK || section == PlayerPowerSettings.CURIOS && hasCurios;
    }
}
