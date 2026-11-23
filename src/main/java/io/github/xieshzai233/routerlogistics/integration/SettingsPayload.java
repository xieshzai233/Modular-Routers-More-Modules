package io.github.xieshzai233.routerlogistics.integration;

import io.github.xieshzai233.routerlogistics.RouterLogistics;
import me.desht.modularrouters.block.tile.ModularRouterBlockEntity;
import me.desht.modularrouters.container.ModuleMenu;
import me.desht.modularrouters.core.ModDataComponents;
import me.desht.modularrouters.logic.compiled.CompiledFluidModule;
import me.desht.modularrouters.logic.settings.TransferDirection;
import me.desht.modularrouters.util.MFLocator;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import net.neoforged.neoforge.network.handling.IPayloadContext;

/**
 * Client → server settings update from the module GUI. Values are re-validated here; unknown keys are dropped.
 */
public record SettingsPayload(MFLocator locator, CompoundTag data) implements CustomPacketPayload {
    public static final Type<SettingsPayload> TYPE =
            new Type<>(ResourceLocation.fromNamespaceAndPath(RouterLogistics.ID, "settings"));
    static final StreamCodec<RegistryFriendlyByteBuf, CompoundTag> TAG =
            new StreamCodec<>() {
                @Override public CompoundTag decode(RegistryFriendlyByteBuf buf) {
                    CompoundTag tag = buf.readNbt();
                    return tag == null ? new CompoundTag() : tag;
                }

                @Override public void encode(RegistryFriendlyByteBuf buf, CompoundTag tag) {
                    buf.writeNbt(tag);
                }
            };
    public static final StreamCodec<RegistryFriendlyByteBuf, SettingsPayload> CODEC = StreamCodec.composite(
            MFLocator.STREAM_CODEC, SettingsPayload::locator,
            TAG, SettingsPayload::data,
            SettingsPayload::new);

    @Override public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }

    public static void handle(SettingsPayload message, IPayloadContext context) {
        context.enqueueWork(() -> apply(context, message));
    }

    private static void apply(IPayloadContext context, SettingsPayload message) {
        var player = context.player();
        if (!(player.containerMenu instanceof ModuleMenu menu)) return;
        if (!menu.getLocator().equals(message.locator()) || !menu.stillValid(player)) return;
        var router = menu.getRouter();
        if (router != null && (router.getLevel() != player.level() || !router.isPermitted(player)
                || player.distanceToSqr(router.getBlockPos().getX() + 0.5, router.getBlockPos().getY() + 0.5,
                router.getBlockPos().getZ() + 0.5) > 64)) return;
        var stack = message.locator().getModuleStack(player);
        var profile = SettingsStore.profile(stack.getItem());
        if (profile == null) return;
        CompoundTag incoming = message.data();
        CompoundTag config = SettingsStore.config(stack);

        var expected = incoming.getCompound("expected");
        var targets = new java.util.HashSet<String>();
        if (!incoming.getCompound(SettingsStore.TARGETS).isEmpty()) {
            for (var target : me.desht.modularrouters.item.module.ITargetedModule.getTargets(stack, false)) {
                targets.add(LogisticsModule.targetKey(target));
            }
        }
        var result = SettingsStore.applyPatch(config, incoming, profile, expected, targets::contains);
        boolean changed = result.changed(), conflict = result.conflict();
        if (incoming.contains("direction") && stack.getItem() instanceof FluidModule3) {
            var current = stack.getOrDefault(ModDataComponents.FLUID_SETTINGS.get(),
                    CompiledFluidModule.FluidModuleSettings.DEFAULT);
            var direction = incoming.getInt("direction") == 1
                    ? TransferDirection.FROM_ROUTER : TransferDirection.TO_ROUTER;
            if (current.direction() != direction && (!expected.contains("direction")
                    || expected.getInt("direction") != (current.direction() == TransferDirection.FROM_ROUTER ? 1 : 0))) {
                conflict = true;
            } else if (current.direction() != direction) {
                stack.set(ModDataComponents.FLUID_SETTINGS.get(), new CompiledFluidModule.FluidModuleSettings(
                        current.maxTransfer(), direction, current.forceEmpty(), current.regulateAbsolute()));
                changed = true;
            }
        }
        if (changed) {
            SettingsStore.bumpRevision(config);
            SettingsStore.saveConfig(stack, config);
            if (router != null) {
                router.setChanged();
                router.recompileNeeded(ModularRouterBlockEntity.RecompileFlag.MODULES);
            } else player.getInventory().setChanged();
        }
        if (conflict) player.displayClientMessage(net.minecraft.network.chat.Component.translatable("gui.routerlogistics.settings_conflict"), false);
    }
}
