package io.github.xieshzai233.routerlogistics.integration;

import java.util.Map;
import java.util.Set;

import com.mojang.brigadier.arguments.IntegerArgumentType;
import com.mojang.brigadier.arguments.StringArgumentType;
import com.mojang.brigadier.context.CommandContext;
import com.mojang.brigadier.exceptions.CommandSyntaxException;
import com.mojang.brigadier.exceptions.SimpleCommandExceptionType;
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
    private static final Map<LogisticsModule.Kind, Set<String>> OPTIONS = Map.of(
            LogisticsModule.Kind.CONDITION, Set.of("threshold", "below", "measure_fluid", "low_threshold", "high_threshold"),
            LogisticsModule.Kind.TIMER, Set.of("threshold", "below", "measure_fluid", "delay", "cooldown", "low_threshold", "high_threshold"),
            LogisticsModule.Kind.ENERGY, Set.of(),
            LogisticsModule.Kind.FLUID, Set.of("transfer_limit", "strategy", "threshold", "below",
                    "low_threshold", "high_threshold"));
    private static final Set<String> ENERGY_OPTIONS = Set.of("priority", "quota", "minimum", "demand");
    private static final Set<String> FLUID_MK3_OPTIONS = Set.of("threshold", "below", "low_threshold", "high_threshold");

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
        source.sendSuccess(() -> Component.translatable("commands.routerlogistics.options"), false);
        if (stack.getItem() instanceof LogisticsModule module) {
            var config = stack.getOrDefault(DataComponents.CUSTOM_DATA, CustomData.EMPTY).copyTag().getCompound(LogisticsModule.CONFIG);
            OPTIONS.get(module.kind()).stream().sorted().forEach(option -> {
                String value = !config.contains(option) ? "—" : option.equals("below") || option.equals("measure_fluid")
                        ? Integer.toString(config.getBoolean(option) ? 1 : 0) : Integer.toString(config.getInt(option));
                option(source, option + ": " + value, "/routerlogistics set " + option + " ");
            });
            if (module.kind() == LogisticsModule.Kind.ENERGY || module.kind() == LogisticsModule.Kind.FLUID) {
                option(source, "targets", "/routerlogistics targets");
                option(source, "target …", "/routerlogistics target ");
            }
            if (module.kind() == LogisticsModule.Kind.FLUID) {
                option(source, "threshold", "/routerlogistics set threshold ");
                option(source, "below", "/routerlogistics set below ");
                option(source, "low_threshold", "/routerlogistics set low_threshold ");
                option(source, "high_threshold", "/routerlogistics set high_threshold ");
            }
        } else if (stack.getItem() instanceof FluidModule3) {
            var config = stack.getOrDefault(DataComponents.CUSTOM_DATA, CustomData.EMPTY).copyTag().getCompound(LogisticsModule.CONFIG);
            FLUID_MK3_OPTIONS.stream().sorted().forEach(setting -> {
                String value = !config.contains(setting) ? "—" : setting.equals("below")
                        ? Integer.toString(config.getBoolean(setting) ? 1 : 0) : Integer.toString(config.getInt(setting));
                option(source, setting + ": " + value, "/routerlogistics set " + setting + " ");
            });
        } else if (stack.getItem() instanceof ChemicalModuleOptions chemical) {
            if (chemical.isDistribution()) {
                option(source, "strategy", "/routerlogistics set strategy ");
                option(source, "low_threshold", "/routerlogistics set low_threshold ");
                option(source, "high_threshold", "/routerlogistics set high_threshold ");
                option(source, "targets", "/routerlogistics targets");
                option(source, "target weight", "/routerlogistics target ");
            } else {
                option(source, "pull (1) / push (0)", "/routerlogistics set pull ");
                option(source, "threshold", "/routerlogistics set threshold ");
                option(source, "below", "/routerlogistics set below ");
                option(source, "low_threshold", "/routerlogistics set low_threshold ");
                option(source, "high_threshold", "/routerlogistics set high_threshold ");
            }

        }
        if (locked(stack)) {
            source.sendSuccess(() -> Component.translatable("commands.routerlogistics.locked"), false);
        }
        return 1;
    }

    private static final String[] LOCK_KEYS = {"routerlogistics_chemical_fault", "routerlogistics_fluid_mk3_fault"};

    static boolean locked(ItemStack stack) {
        var tag = stack.getOrDefault(DataComponents.CUSTOM_DATA, CustomData.EMPTY).copyTag();
        if (tag.getCompound(LogisticsModule.STATE).getBoolean("locked")) return true;
        for (String key : LOCK_KEYS) {
            if (tag.getBoolean(key)) return true;
        }
        return false;
    }

    private static int unlock(CommandContext<CommandSourceStack> context) throws CommandSyntaxException {
        var source = context.getSource();
        var stack = source.getPlayerOrException().getMainHandItem();
        if (stack.isEmpty() || !locked(stack)) throw INVALID.create();
        CustomData.update(DataComponents.CUSTOM_DATA, stack, data -> {
            data.remove(LOCK_KEYS[0]);
            data.remove(LOCK_KEYS[1]);
            var state = data.getCompound(LogisticsModule.STATE);
            state.remove("locked");
            data.put(LogisticsModule.STATE, state);
        });
        source.sendSuccess(() -> Component.translatable("commands.routerlogistics.unlocked"), false);
        return 1;
    }

    static boolean writable(LogisticsModule.Kind kind, String key, int index) {
        if (index == 0) return OPTIONS.get(kind).contains(key);
        return kind == LogisticsModule.Kind.ENERGY ? ENERGY_OPTIONS.contains(key)
                : kind == LogisticsModule.Kind.FLUID && key.equals("weight");
    }

    static boolean writable(boolean distribution, String key, int index) {
        if (distribution) {
            return index == 0 && (key.equals("strategy") || key.equals("threshold") || key.equals("below")
                    || key.equals("low_threshold") || key.equals("high_threshold"))
                    || index > 0 && key.equals("weight");
        }
        return index == 0 && (key.equals("pull") || key.equals("threshold") || key.equals("below")
                || key.equals("low_threshold") || key.equals("high_threshold"));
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

    private static boolean booleanOption(String key) {
        return key.equals("below") || key.equals("measure_fluid") || key.equals("pull");
    }

    private static int set(CommandContext<CommandSourceStack> c, int index) throws CommandSyntaxException {
        var source = c.getSource();
        var stack = source.getPlayerOrException().getMainHandItem();
        String key = StringArgumentType.getString(c, "option");
        int value = IntegerArgumentType.getInteger(c, "value");
        boolean accepted = switch (stack.getItem()) {
            case LogisticsModule module -> writable(module.kind(), key, index);
            case FluidModule3 ignored -> index == 0 && FLUID_MK3_OPTIONS.contains(key);
            case ChemicalModuleOptions chemical -> writable(chemical.isDistribution(), key, index);
            default -> false;
        };
        if (!accepted || (value < 0 && !key.equals("priority")) || (key.equals("weight") && value == 0)
                || ((booleanOption(key)) && value > 1)
                || (key.equals("strategy") && value > 2)) throw INVALID.create();
        var boundTargets = index == 0 ? java.util.List.<me.desht.modularrouters.logic.ModuleTarget>of()
                : LogisticsModule.orderedTargets(me.desht.modularrouters.item.module.ITargetedModule.getTargets(stack, false));
        if (index > boundTargets.size()) throw INVALID.create();
        String targetKey = index == 0 ? null : LogisticsModule.targetKey(boundTargets.get(index - 1));
        CustomData.update(DataComponents.CUSTOM_DATA, stack, data -> {
            var config = data.getCompound(LogisticsModule.CONFIG);
            var byTarget = config.getCompound("targets");
            var destination = targetKey == null ? config : byTarget.getCompound(targetKey);
            if (booleanOption(key)) destination.putBoolean(key, value != 0);
            else destination.putInt(key, value);
            if (targetKey != null) {
                var existing = boundTargets.stream().map(LogisticsModule::targetKey).collect(java.util.stream.Collectors.toSet());
                for (String stored : Set.copyOf(byTarget.getAllKeys())) {
                    if (!existing.contains(stored)) byTarget.remove(stored);
                }
                byTarget.put(targetKey, destination);
                config.put("targets", byTarget);
            }
            config.putLong("revision", config.getLong("revision") + 1);
            data.put(LogisticsModule.CONFIG, config);
        });
        source.sendSuccess(() -> Component.translatable("commands.routerlogistics.updated"), false);
        return 1;
    }
}
