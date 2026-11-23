package io.github.xieshzai233.routerlogistics.integration;

import io.github.xieshzai233.routerlogistics.RouterLogistics;
import io.github.xieshzai233.routerlogistics.logic.SettingSpec;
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
    private static final StreamCodec<RegistryFriendlyByteBuf, CompoundTag> TAG =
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
        if (!menu.getLocator().equals(message.locator())) return;
        var stack = message.locator().getModuleStack(player);
        var profile = SettingsStore.profile(stack.getItem());
        if (profile == null) return;
        CompoundTag incoming = message.data();
        CompoundTag config = SettingsStore.config(stack);

        for (SettingSpec.Field field : SettingSpec.global(profile)) {
            if (incoming.contains(field.key())) SettingsStore.write(config, field, incoming.getInt(field.key()));
        }
        if (config.contains("low_threshold") && config.contains("high_threshold")
                && !SettingSpec.validPair(config.getInt("low_threshold"), config.getInt("high_threshold"))) {
            config.remove("low_threshold");
            config.remove("high_threshold");
        }
        CompoundTag incomingTargets = incoming.getCompound(SettingsStore.TARGETS);
        for (String key : incomingTargets.getAllKeys()) {
            CompoundTag source = incomingTargets.getCompound(key);
            CompoundTag destination = SettingsStore.targetTag(config, key);
            for (SettingSpec.Field field : SettingSpec.target(profile)) {
                if (source.contains(field.key())) SettingsStore.write(destination, field, source.getInt(field.key()));
            }
            if (!destination.isEmpty()) SettingsStore.storeTargetTag(config, key, destination);
        }
        SettingsStore.bumpRevision(config);
        SettingsStore.saveConfig(stack, config);
        if (incoming.contains("direction") && stack.getItem() instanceof FluidModule3) {
            var current = stack.getOrDefault(ModDataComponents.FLUID_SETTINGS.get(),
                    CompiledFluidModule.FluidModuleSettings.DEFAULT);
            var direction = incoming.getInt("direction") == 1
                    ? TransferDirection.FROM_ROUTER : TransferDirection.TO_ROUTER;
            stack.set(ModDataComponents.FLUID_SETTINGS.get(), new CompiledFluidModule.FluidModuleSettings(
                    current.maxTransfer(), direction, current.forceEmpty(), current.regulateAbsolute()));
        }
        message.locator().getRouter(player.level()).ifPresent(router ->
                router.recompileNeeded(ModularRouterBlockEntity.RecompileFlag.MODULES));
    }
}
