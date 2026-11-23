package io.github.xieshzai233.routerlogistics.integration;

import java.util.Set;

import com.mojang.brigadier.arguments.IntegerArgumentType;
import com.mojang.brigadier.arguments.StringArgumentType;
import com.mojang.brigadier.context.CommandContext;
import com.mojang.brigadier.exceptions.CommandSyntaxException;
import com.mojang.brigadier.exceptions.SimpleCommandExceptionType;
import io.github.xieshzai233.routerlogistics.logic.SettingSpec;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.core.component.DataComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.CustomData;
import net.neoforged.neoforge.event.RegisterCommandsEvent;

/** Typed, server-side configuration. Only held modules or accessible nearby routers are mutable. */
public final class LogisticsCommands {
    private static final int MAX = 1_000_000;
    private static final SimpleCommandExceptionType INVALID = new SimpleCommandExceptionType(
            Component.translatable("commands.routerlogistics.invalid"));

    private LogisticsCommands() {}

    public static void register(RegisterCommandsEvent event) {
        var root = Commands.literal("routerlogistics").executes(LogisticsCommands::showOptions);
        root.then(Commands.literal("set")
                .then(Commands.argument("option", StringArgumentType.word())
                        .then(Commands.argument("value", IntegerArgumentType.integer(-MAX, MAX))
                                .executes(context -> set(context, 0)))));
        root.then(Commands.literal("unlock").executes(LogisticsCommands::unlock));
        root.then(Commands.literal("targets").executes(LogisticsCommands::listTargets));
        root.then(Commands.literal("target")
                .then(Commands.argument("index", IntegerArgumentType.integer(1, 8))
                        .then(Commands.argument("option", StringArgumentType.word())
                                .then(Commands.argument("value", IntegerArgumentType.integer(-MAX, MAX))
                                        .executes(context -> set(context, IntegerArgumentType.getInteger(context, "index")))))));
        event.getDispatcher().register(root);
    }

    private static int showOptions(CommandContext<CommandSourceStack> context) throws CommandSyntaxException {
        var source = context.getSource();
        var stack = source.getPlayerOrException().getMainHandItem();
        var profile = SettingsStore.profile(stack.getItem());
        if (profile == null) throw INVALID.create();
        source.sendSuccess(() -> Component.translatable("commands.routerlogistics.options"), false);
        var config = SettingsStore.config(stack);
        for (SettingSpec.Field field : SettingSpec.global(profile)) {
            String value = field.type() == SettingSpec.Type.BOOL
                    ? Integer.toString(config.getBoolean(field.key()) ? 1 : 0)
                    : config.contains(field.key()) ? Integer.toString(config.getInt(field.key())) : "—";
            option(source, field.key() + ": " + value, "/routerlogistics set " + field.key() + " ");
        }
        if (!SettingSpec.target(profile).isEmpty()) {
            option(source, "targets", "/routerlogistics targets");
            option(source, "target …", "/routerlogistics target ");
        }
        reportQuarantine(source, stack);
        return 1;
    }

    private static void reportQuarantine(CommandSourceStack source, ItemStack stack) {
        var state = SettingsStore.state(stack);
        for (String key : state.getAllKeys()) {
            if (!key.startsWith("quarantine_")) continue;
            var entry = state.getCompound(key);
            int strikes = entry.getInt("strikes");
            if (strikes <= 0) continue;
            long now = source.getLevel().getGameTime();
            long remaining = Math.max(0, entry.getLong("retry") - now);
            String target = key.substring("quarantine_".length());
            source.sendSuccess(() -> Component.translatable("commands.routerlogistics.quarantined",
                    target, entry.getString("reason"), strikes, (remaining + 19) / 20), false);
        }
    }

    private static void option(CommandSourceStack source, String label, String suggestion) {
        source.sendSuccess(() -> Component.literal("[" + label + "]").withStyle(style -> style
                .withColor(net.minecraft.ChatFormatting.AQUA)
                .withClickEvent(new net.minecraft.network.chat.ClickEvent(
                        net.minecraft.network.chat.ClickEvent.Action.SUGGEST_COMMAND, suggestion))), false);
    }

    private static int listTargets(CommandContext<CommandSourceStack> context) throws CommandSyntaxException {
        var source = context.getSource();
        var stack = source.getPlayerOrException().getMainHandItem();
        if (!(stack.getItem() instanceof me.desht.modularrouters.item.module.ITargetedModule)) {
            throw INVALID.create();
        }
        var targets = LogisticsModule.orderedTargets(me.desht.modularrouters.item.module.ITargetedModule.getTargets(stack, false));
        if (targets.isEmpty()) throw INVALID.create();
        for (int i = 0; i < targets.size(); i++) {
            var target = targets.get(i);
            int number = i + 1;
            source.sendSuccess(() -> Component.literal(number + ": " + target.gPos.dimension().location()
                    + " " + target.gPos.pos().toShortString() + " / " + (target.face == null ? "—" : target.face.getName())), false);
        }
        return targets.size();
    }

    private static int unlock(CommandContext<CommandSourceStack> context) throws CommandSyntaxException {
        var source = context.getSource();
        var stack = source.getPlayerOrException().getMainHandItem();
        if (stack.isEmpty()) throw INVALID.create();
        SettingsStore.clearFaults(stack);
        CustomData.update(DataComponents.CUSTOM_DATA, stack, data -> {
            data.remove("routerlogistics_chemical_fault");
            data.remove("routerlogistics_fluid_mk3_fault");
        });
        source.sendSuccess(() -> Component.translatable("commands.routerlogistics.unlocked"), false);
        return 1;
    }

    private static int set(CommandContext<CommandSourceStack> c, int index) throws CommandSyntaxException {
        var source = c.getSource();
        var stack = source.getPlayerOrException().getMainHandItem();
        var profile = SettingsStore.profile(stack.getItem());
        if (profile == null) throw INVALID.create();
        String key = StringArgumentType.getString(c, "option");
        int value = IntegerArgumentType.getInteger(c, "value");
        boolean perTarget = index > 0;
        if (!SettingSpec.valid(profile, key, value, perTarget)) throw INVALID.create();

        var config = SettingsStore.config(stack);
        if (perTarget) {
            var boundTargets = LogisticsModule.orderedTargets(
                    me.desht.modularrouters.item.module.ITargetedModule.getTargets(stack, false));
            if (index > boundTargets.size()) throw INVALID.create();
            String targetKey = LogisticsModule.targetKey(boundTargets.get(index - 1));
            var settings = SettingsStore.targetTag(config, targetKey);
            SettingsStore.write(settings, field(profile, key, true), value);
            SettingsStore.storeTargetTag(config, targetKey, settings);
            pruneStaleTargets(config, boundTargets);
        } else {
            var field = field(profile, key, false);
            SettingsStore.write(config, field, value);
            if ((key.equals("low_threshold") || key.equals("high_threshold"))
                    && config.contains("low_threshold") && config.contains("high_threshold")
                    && !SettingSpec.validPair(config.getInt("low_threshold"), config.getInt("high_threshold"))) {
                throw INVALID.create();
            }
        }
        SettingsStore.bumpRevision(config);
        SettingsStore.saveConfig(stack, config);
        source.sendSuccess(() -> Component.translatable("commands.routerlogistics.updated"), false);
        return 1;
    }

    private static SettingSpec.Field field(SettingSpec.Profile profile, String key, boolean perTarget) {
        for (SettingSpec.Field field : perTarget ? SettingSpec.target(profile) : SettingSpec.global(profile)) {
            if (field.key().equals(key)) return field;
        }
        throw new IllegalArgumentException(key);
    }

    private static void pruneStaleTargets(net.minecraft.nbt.CompoundTag config,
                                          java.util.List<me.desht.modularrouters.logic.ModuleTarget> targets) {
        var live = targets.stream().map(LogisticsModule::targetKey).collect(java.util.stream.Collectors.toSet());
        var byTarget = config.getCompound(SettingsStore.TARGETS);
        for (String stored : Set.copyOf(byTarget.getAllKeys())) {
            if (!live.contains(stored)) byTarget.remove(stored);
        }
        config.put(SettingsStore.TARGETS, byTarget);
    }

}
