package io.github.xieshzai233.routerlogistics.integration;

import java.util.Map;
import java.util.Set;

import com.mojang.brigadier.arguments.IntegerArgumentType;
import com.mojang.brigadier.arguments.StringArgumentType;
import com.mojang.brigadier.builder.LiteralArgumentBuilder;
import com.mojang.brigadier.context.CommandContext;
import com.mojang.brigadier.exceptions.CommandSyntaxException;
import com.mojang.brigadier.exceptions.SimpleCommandExceptionType;
import com.yuuhamu.routerupgradecore.api.ModuleKind;
import io.github.xieshzai233.routerlogistics.logic.ChemicalMode;
import io.github.xieshzai233.routerlogistics.logic.ModuleChemicalFilter;
import me.desht.modularrouters.block.tile.ModularRouterBlockEntity;
import mekanism.api.MekanismAPI;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.commands.arguments.ResourceLocationArgument;
import net.minecraft.commands.arguments.coordinates.BlockPosArgument;
import net.minecraft.core.component.DataComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.component.CustomData;
import net.neoforged.neoforge.event.RegisterCommandsEvent;

/** Typed, server-side configuration. Only held modules or accessible nearby routers are mutable. */
public final class LogisticsCommands {
    private static final int MAX = 1_000_000;
    private static final SimpleCommandExceptionType INVALID = new SimpleCommandExceptionType(
            Component.translatable("commands.routerlogistics.invalid"));
    private static final Map<LogisticsModule.Kind, Set<String>> OPTIONS = Map.of(
            LogisticsModule.Kind.CONDITION, Set.of("threshold", "below", "measure_fluid"),
            LogisticsModule.Kind.TIMER, Set.of("threshold", "below", "measure_fluid", "delay", "cooldown"),
            LogisticsModule.Kind.ENERGY, Set.of(),
            LogisticsModule.Kind.FLUID, Set.of("transfer_limit", "strategy"));
    private static final Set<String> ENERGY_OPTIONS = Set.of("priority", "quota", "minimum", "demand");

    private LogisticsCommands() {}

    public static void register(RegisterCommandsEvent event) {
        var root = Commands.literal("routerlogistics").executes(LogisticsCommands::showOptions);
        root.then(Commands.literal("set")
                .then(Commands.argument("option", StringArgumentType.word())
                        .then(Commands.argument("value", IntegerArgumentType.integer(-MAX, MAX))
                                .executes(context -> set(context, 0)))));
        root.then(Commands.literal("targets").executes(LogisticsCommands::listTargets));
        root.then(Commands.literal("target")
                .then(Commands.argument("index", IntegerArgumentType.integer(1, 8))
                        .then(Commands.argument("option", StringArgumentType.word())
                                .then(Commands.argument("value", IntegerArgumentType.integer(-MAX, MAX))
                                        .executes(context -> set(context, IntegerArgumentType.getInteger(context, "index")))))));
        root.then(Commands.literal("module_filter")
                .then(Commands.literal("clear").executes(c -> configureHeldFilter(c, null, "")))
                .then(heldFilter("whitelist", false)).then(heldFilter("blacklist", true)));
        var router = Commands.argument("router", BlockPosArgument.blockPos())
                .then(chemical("whitelist", null, false)).then(chemical("blacklist", null, true));
        for (var kind : ModuleKind.values()) {
            router.then(Commands.literal(kind.name().toLowerCase(java.util.Locale.ROOT))
                    .then(chemical("whitelist", kind, false)).then(chemical("blacklist", kind, true)));
        }
        root.then(Commands.literal("chemical").then(router));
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
        } else if (stack.getItem() instanceof ChemicalModule chemical) {
            if (chemical.variant() == ChemicalModule.Variant.DISTRIBUTION) {
                option(source, "strategy", "/routerlogistics set strategy ");
                option(source, "targets", "/routerlogistics targets");
                option(source, "target weight", "/routerlogistics target ");
            } else {
                option(source, "pull (1) / push (0)", "/routerlogistics set pull ");
            }
        } else {
            option(source, "module whitelist", "/routerlogistics module_filter whitelist ");
            option(source, "module blacklist", "/routerlogistics module_filter blacklist ");
            option(source, "clear module filter", "/routerlogistics module_filter clear");
            option(source, "router filter", "/routerlogistics chemical ");
        }
        return 1;
    }

    private static void option(CommandSourceStack source, String label, String suggestion) {
        source.sendSuccess(() -> Component.literal("[" + label + "]").withStyle(style -> style
                .withColor(net.minecraft.ChatFormatting.AQUA)
                .withClickEvent(new net.minecraft.network.chat.ClickEvent(
                        net.minecraft.network.chat.ClickEvent.Action.SUGGEST_COMMAND, suggestion))), false);
    }

    private static LiteralArgumentBuilder<CommandSourceStack> heldFilter(String mode, boolean blacklist) {
        return Commands.literal(mode).executes(c -> configureHeldFilter(c, blacklist, ""))
                .then(Commands.argument("chemicals", StringArgumentType.greedyString())
                        .executes(c -> configureHeldFilter(c, blacklist, StringArgumentType.getString(c, "chemicals"))));
    }

    private static int configureHeldFilter(CommandContext<CommandSourceStack> context, Boolean blacklist,
                                           String values) throws CommandSyntaxException {
        var source = context.getSource();
        var player = source.getPlayerOrException();
        var chemicals = new java.util.LinkedHashSet<ResourceLocation>();
        if (!values.isBlank()) {
            for (String value : values.strip().split("[\\s,]+")) {
                var id = ResourceLocation.tryParse(value);
                if (id == null || id.equals(MekanismAPI.EMPTY_CHEMICAL_NAME)
                        || !MekanismAPI.CHEMICAL_REGISTRY.containsKey(id)) throw INVALID.create();
                chemicals.add(id);
                if (chemicals.size() > ModuleChemicalFilter.MAX_CHEMICALS) throw INVALID.create();
            }
        }
        if (!ModuleChemicalFilter.configure(player.getMainHandItem(), blacklist, chemicals)) throw INVALID.create();
        source.sendSuccess(() -> Component.translatable("commands.routerlogistics.updated"), false);
        return 1;
    }

    private static LiteralArgumentBuilder<CommandSourceStack> chemical(String mode, ModuleKind kind, boolean blacklist) {
        return Commands.literal(mode)
                .then(Commands.literal("clear").executes(c -> configureChemical(c, kind, blacklist, null, false)))
                .then(Commands.literal("add").then(Commands.argument("chemical", ResourceLocationArgument.id())
                        .suggests((context, builder) -> net.minecraft.commands.SharedSuggestionProvider.suggestResource(
                                MekanismAPI.CHEMICAL_REGISTRY.keySet(), builder))
                        .executes(c -> configureChemical(c, kind, blacklist, ResourceLocationArgument.getId(c, "chemical"), true))))
                .then(Commands.literal("remove").then(Commands.argument("chemical", ResourceLocationArgument.id())
                        .executes(c -> configureChemical(c, kind, blacklist, ResourceLocationArgument.getId(c, "chemical"), false))));
    }

    private static int configureChemical(CommandContext<CommandSourceStack> c, ModuleKind kind, boolean blacklist,
                                         ResourceLocation id, boolean add) throws CommandSyntaxException {
        var source = c.getSource();
        var player = source.getPlayerOrException();
        var pos = BlockPosArgument.getLoadedBlockPos(c, "router");
        if (player.level() != source.getLevel() || pos.distToCenterSqr(player.getX(), player.getY(), player.getZ()) > 64
                || !(source.getLevel().getBlockEntity(pos) instanceof ModularRouterBlockEntity router)
                || !router.isPermitted(player) || (add && (id.equals(MekanismAPI.EMPTY_CHEMICAL_NAME)
                || !MekanismAPI.CHEMICAL_REGISTRY.containsKey(id)))
                || !ChemicalMode.configureFilter(router, kind, blacklist, id, add)) throw INVALID.create();
        source.sendSuccess(() -> Component.translatable("commands.routerlogistics.updated"), false);
        return 1;
    }

    private static int listTargets(CommandContext<CommandSourceStack> context) throws CommandSyntaxException {
        var source = context.getSource();
        var stack = source.getPlayerOrException().getMainHandItem();
        if (!(stack.getItem() instanceof LogisticsModule) && !(stack.getItem() instanceof ChemicalModule.Bound)) {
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
            case LogisticsModule module -> index == 0 ? OPTIONS.get(module.kind()).contains(key)
                    : module.kind() == LogisticsModule.Kind.ENERGY ? ENERGY_OPTIONS.contains(key)
                    : module.kind() == LogisticsModule.Kind.FLUID && key.equals("weight");
            case ChemicalModule chemical -> chemical.variant() == ChemicalModule.Variant.DISTRIBUTION
                    ? index == 0 && key.equals("strategy") || index > 0 && key.equals("weight")
                    : index == 0 && key.equals("pull");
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
