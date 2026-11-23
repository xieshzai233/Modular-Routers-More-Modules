package io.github.xieshzai233.routerlogistics.logic;

import java.util.List;

/**
 * Single source of truth for every configurable key: which module profile has it, its type and its range.
 * The command front-end and the in-GUI front-end both validate through here.
 */
public final class SettingSpec {
    private SettingSpec() {}

    public enum Profile { TIMER, FLUID_DISTRIBUTION, FLUID_MK3, CHEMICAL_SINGLE, CHEMICAL_DISTRIBUTION }

    public enum Type { INT, BOOL, CHOICE }

    public record Field(String key, Type type, int min, int max) {
        public boolean accepts(int value) { return value >= min && value <= max; }
        public int clamp(int value) { return Math.max(min, Math.min(max, value)); }
    }

    private static final Field BELOW = new Field("below", Type.CHOICE, 0, 1);
    private static final Field FLUID = new Field("measure_fluid", Type.BOOL, 0, 1);
    public static final Field THRESHOLD = new Field("threshold", Type.INT, 0, 1_000_000);
    private static final Field LOW = new Field("low_threshold", Type.INT, 0, 1_000_000);
    private static final Field HIGH = new Field("high_threshold", Type.INT, 0, 1_000_000);
    private static final Field DELAY = new Field("delay", Type.INT, 0, 1_000_000);
    private static final Field COOLDOWN = new Field("cooldown", Type.INT, 0, 1_000_000);
    private static final Field LIMIT = new Field("transfer_limit", Type.INT, 0, 1_000_000);
    private static final Field STRATEGY = new Field("strategy", Type.CHOICE, 0, 2);
    private static final Field PULL = new Field("pull", Type.BOOL, 0, 1);
    private static final Field WEIGHT = new Field("weight", Type.INT, 1, 1_000_000);
    private static final Field TIMING = new Field("cooldown", Type.INT, 0, 1_000_000);

    private static final List<Field> TIMER = List.of(DELAY, COOLDOWN, BELOW, FLUID, THRESHOLD);
    private static final List<Field> FLUID_DISTRIBUTION = List.of(LIMIT, STRATEGY, PULL, TIMING);
    private static final List<Field> FLUID_MK3 = List.of(TIMING);
    private static final List<Field> CHEMICAL_SINGLE = List.of(PULL, TIMING);
    private static final List<Field> CHEMICAL_DISTRIBUTION = List.of(STRATEGY, PULL, TIMING);

    public static List<Field> global(Profile profile) {
        return switch (profile) {
            case TIMER -> TIMER;
            case FLUID_DISTRIBUTION -> FLUID_DISTRIBUTION;
            case FLUID_MK3 -> FLUID_MK3;
            case CHEMICAL_SINGLE -> CHEMICAL_SINGLE;
            case CHEMICAL_DISTRIBUTION -> CHEMICAL_DISTRIBUTION;
        };
    }

    public static List<Field> target(Profile profile) {
        return switch (profile) {
            case FLUID_DISTRIBUTION, CHEMICAL_DISTRIBUTION -> List.of(WEIGHT);
            default -> List.of();
        };
    }

    /** Presentation only: keep push settings stored, but never display inactive controls for pulling. */
    public static List<Field> visibleGlobal(Profile profile, boolean pull) {
        return global(profile).stream().filter(field -> !pull || !field.key().equals("strategy")).toList();
    }

    public static List<Field> visibleTargets(Profile profile, boolean pull) {
        return pull ? List.of() : target(profile);
    }

    public static int fluidDirectionChoice(boolean fromRouter) { return fromRouter ? 1 : 0; }

    /** Value the runtime actually uses when the key is absent; the GUI must show the same number. */
    public static int defaultValue(Field field) {
        return switch (field.key()) {
            case "transfer_limit" -> 250;
            case "delay", "cooldown" -> 20;
            case "weight", "threshold" -> 1;
            case "strategy", "pull", "below", "measure_fluid" -> 0;
            default -> field.min();
        };
    }

    public static boolean valid(Profile profile, String key, int value, boolean perTarget) {
        for (Field field : perTarget ? target(profile) : global(profile)) {
            if (field.key().equals(key)) return field.accepts(value);
        }
        return false;
    }

    /** A dual threshold is only usable when the two bounds cannot cross. */
    public static boolean validPair(int low, int high) {
        return high > low;
    }
}
