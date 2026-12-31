package com.oz_coden.dust.client;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/** Repeated cases use the same input and distance, in reverse order. */
public final class BatchPlan {
    public enum Kind {
        BASELINE, EMPTY_FRAME, ITEM, GLOW_ITEM, BLOCK, BLANK_SIGN, TEXT, GLOW_TEXT,
        CHEST, STAND, EQUIPPED, MAP, STORAGE
    }

    public enum Mode { BORDER_CACHE, BOTH_CACHE, FLAT_ICON, FLAT, ICON, BORDER, MODEL_CACHE, AUTO_TEXT, SNAPSHOT, SWEEP_SCAN, SWEEP_CACHE, SWEEP_PLANE, STANDARD, PLAIN, SHADOW, REDUCED, EARLY,
        WALL, WALL_LATE, WALL_EARLY, HALF, HALF_EARLY,
        OPEN_SCAN, OPEN_CACHE, HALF_SCAN, HALF_CACHE, WALL_SCAN, WALL_CACHE, LEAF_CLEAR, LEAF_OPAQUE,
        OPEN_AUTO, HALF_AUTO, WALL_AUTO, OPEN_REST, HALF_REST, WALL_REST, OPEN_GROUP, HALF_GROUP, WALL_GROUP,
        OPEN_PLANE, HALF_PLANE, WALL_PLANE, OPEN_SMART, HALF_SMART, WALL_SMART,
        DECORATED, NO_GLINT, NO_TRIM, NO_ARMOR, NO_HANDS,
        WINGS, NO_WINGS, BARE }

    public record Scene(int pass, Kind kind, int distance, Mode mode) {
        public boolean reduced() { return mode == Mode.REDUCED; }
    }

    private BatchPlan() {}

    public static List<Scene> scenes(boolean map) {
        var plan = new ArrayList<Scene>();
        for (Kind kind : Kind.values()) {
            if (kind != Kind.STORAGE && (kind != Kind.MAP || map)) plan.add(new Scene(1, kind, 10, Mode.STANDARD));
        }
        for (Kind kind : List.of(Kind.GLOW_ITEM, Kind.GLOW_TEXT, Kind.BLOCK)) {
            plan.add(new Scene(1, kind, 24, Mode.STANDARD));
            plan.add(new Scene(1, kind, 24, Mode.REDUCED));
        }
        return mirror(plan);
    }

    /** Nine cases, two passes, nominally 54 seconds before the one-minute idle threshold. */
    public static List<Scene> batch5() {
        var plan = new ArrayList<Scene>();
        for (Kind kind : List.of(Kind.BASELINE, Kind.TEXT, Kind.GLOW_TEXT)) {
            plan.add(new Scene(1, kind, 10, Mode.STANDARD));
        }
        plan.add(new Scene(1, Kind.GLOW_TEXT, 10, Mode.PLAIN));
        plan.add(new Scene(1, Kind.GLOW_TEXT, 10, Mode.SHADOW));
        plan.add(new Scene(1, Kind.GLOW_ITEM, 10, Mode.STANDARD));
        for (Mode mode : List.of(Mode.STANDARD, Mode.REDUCED, Mode.EARLY)) {
            plan.add(new Scene(1, Kind.GLOW_ITEM, 24, mode));
        }
        return mirror(plan);
    }

    /** Compare identical visible geometry with and without hidden render states. */
    public static List<Scene> batch6(boolean map) {
        var plan = new ArrayList<Scene>();
        for (Kind kind : List.of(Kind.BASELINE, Kind.CHEST, Kind.ITEM, Kind.STORAGE)) {
            plan.add(new Scene(1, kind, 10, Mode.STANDARD));
        }
        for (Mode mode : List.of(Mode.HALF, Mode.HALF_EARLY, Mode.WALL, Mode.WALL_LATE, Mode.WALL_EARLY)) {
            plan.add(new Scene(1, Kind.STORAGE, 10, mode));
        }
        for (Kind kind : List.of(Kind.GLOW_TEXT, Kind.MAP)) {
            if (kind == Kind.MAP && !map) continue;
            for (Mode mode : List.of(Mode.STANDARD, Mode.WALL, Mode.WALL_EARLY)) {
                plan.add(new Scene(1, kind, 10, mode));
            }
        }
        return mirror(plan);
    }

    public static List<Scene> batch7(boolean map) {
        var plan = new ArrayList<Scene>();
        for (Mode mode : List.of(Mode.STANDARD, Mode.OPEN_SCAN, Mode.OPEN_CACHE,
                Mode.HALF, Mode.HALF_SCAN, Mode.HALF_CACHE, Mode.WALL, Mode.WALL_SCAN, Mode.WALL_CACHE,
                Mode.LEAF_CLEAR, Mode.LEAF_OPAQUE)) {
            plan.add(new Scene(1, Kind.STORAGE, 10, mode));
        }
        for (Kind kind : List.of(Kind.GLOW_TEXT, Kind.MAP)) {
            if (kind == Kind.MAP && !map) continue;
            for (Mode mode : List.of(Mode.WALL, Mode.WALL_SCAN, Mode.WALL_CACHE)) {
                plan.add(new Scene(1, kind, 10, mode));
            }
        }
        return mirror(plan);
    }

    public static List<Scene> batch8() {
        var plan = new ArrayList<Scene>();
        for (Mode mode : List.of(Mode.STANDARD, Mode.OPEN_CACHE, Mode.OPEN_AUTO,
                Mode.HALF, Mode.HALF_CACHE, Mode.HALF_AUTO, Mode.WALL, Mode.WALL_CACHE, Mode.WALL_AUTO)) {
            plan.add(new Scene(1, Kind.STORAGE, 10, mode));
        }
        for (Mode mode : List.of(Mode.DECORATED, Mode.NO_GLINT, Mode.NO_TRIM, Mode.NO_ARMOR,
                Mode.NO_HANDS, Mode.BARE, Mode.WINGS, Mode.NO_WINGS)) {
            plan.add(new Scene(1, Kind.EQUIPPED, 10, mode));
        }
        return mirror(plan);
    }

    public static List<Scene> batch9() {
        var plan = new ArrayList<Scene>();
        for (Mode mode : List.of(Mode.OPEN_CACHE, Mode.OPEN_REST, Mode.OPEN_GROUP, Mode.OPEN_AUTO,
                Mode.HALF_CACHE, Mode.HALF_REST, Mode.HALF_GROUP, Mode.HALF_AUTO,
                Mode.WALL_CACHE, Mode.WALL_REST, Mode.WALL_GROUP, Mode.WALL_AUTO)) {
            plan.add(new Scene(1, Kind.STORAGE, 10, mode));
        }
        return mirror(plan);
    }

    public static List<Scene> batch10() {
        var plan = new ArrayList<Scene>();
        for (Mode mode : List.of(Mode.OPEN_CACHE, Mode.OPEN_GROUP, Mode.OPEN_PLANE, Mode.OPEN_REST, Mode.OPEN_SMART,
                Mode.HALF_CACHE, Mode.HALF_GROUP, Mode.HALF_PLANE, Mode.HALF_REST, Mode.HALF_SMART,
                Mode.WALL_CACHE, Mode.WALL_GROUP, Mode.WALL_PLANE, Mode.WALL_REST, Mode.WALL_SMART)) {
            plan.add(new Scene(1, Kind.STORAGE, 10, mode));
        }
        return mirror(plan);
    }

    /** Compare frames, optionally the held map, and sign outlines at two ranges. */
    public static List<Scene> batch15(boolean map) {
        var plan = new ArrayList<Scene>();
        for (int distance : List.of(10, 20)) {
            for (Mode mode : List.of(Mode.STANDARD, Mode.BOTH_CACHE, Mode.ICON, Mode.FLAT_ICON)) {
                plan.add(new Scene(1, Kind.STORAGE, distance, mode));
            }
            if (map) {
                for (Mode mode : List.of(Mode.STANDARD, Mode.BORDER_CACHE, Mode.ICON)) {
                    plan.add(new Scene(1, Kind.MAP, distance, mode));
                }
            }
            for (Mode mode : List.of(Mode.STANDARD, Mode.AUTO_TEXT, Mode.PLAIN, Mode.SNAPSHOT)) {
                plan.add(new Scene(1, Kind.GLOW_TEXT, distance, mode));
            }
        }
        return mirror(plan);
    }

    public static List<Scene> batch14() {
        var plan = new ArrayList<Scene>();
        for (Kind kind : List.of(Kind.BLOCK, Kind.ITEM, Kind.GLOW_ITEM, Kind.STORAGE)) {
            for (Mode mode : List.of(Mode.STANDARD, Mode.BORDER_CACHE, Mode.BOTH_CACHE,
                    Mode.FLAT, Mode.ICON, Mode.FLAT_ICON)) {
                plan.add(new Scene(1, kind, 10, mode));
            }
        }
        return mirror(plan);
    }

    public static List<Scene> batch13() {
        var plan = new ArrayList<Scene>();
        for (Kind kind : List.of(Kind.BLOCK, Kind.ITEM, Kind.GLOW_ITEM, Kind.STORAGE)) {
            for (Mode mode : List.of(Mode.STANDARD, Mode.MODEL_CACHE, Mode.FLAT, Mode.ICON, Mode.BORDER)) {
                plan.add(new Scene(1, kind, 10, mode));
            }
        }
        return mirror(plan);
    }

    public static List<Scene> batch12() {
        var plan = new ArrayList<Scene>();
        for (Kind kind : List.of(Kind.ITEM, Kind.GLOW_ITEM, Kind.BLOCK, Kind.STORAGE)) {
            plan.add(new Scene(1, kind, 10, Mode.STANDARD));
            plan.add(new Scene(1, kind, 10, Mode.MODEL_CACHE));
        }
        for (int distance : new int[]{7, 10}) {
            for (Mode mode : List.of(Mode.STANDARD, Mode.AUTO_TEXT, Mode.PLAIN)) {
                plan.add(new Scene(1, Kind.GLOW_TEXT, distance, mode));
            }
        }
        return mirror(plan);
    }

    public static List<Scene> batch11() {
        var plan = new ArrayList<Scene>();
        for (Kind kind : List.of(Kind.ITEM, Kind.GLOW_ITEM, Kind.TEXT, Kind.GLOW_TEXT, Kind.STORAGE)) {
            plan.add(new Scene(1, kind, 10, Mode.STANDARD));
            plan.add(new Scene(1, kind, 10, Mode.SNAPSHOT));
        }
        for (Mode mode : List.of(Mode.SWEEP_SCAN, Mode.SWEEP_CACHE, Mode.SWEEP_PLANE)) {
            plan.add(new Scene(1, Kind.STORAGE, 10, mode));
        }
        return mirror(plan);
    }

    private static List<Scene> mirror(ArrayList<Scene> plan) {
        var reverse = new ArrayList<>(plan);
        Collections.reverse(reverse);
        for (var scene : reverse) plan.add(new Scene(2, scene.kind(), scene.distance(), scene.mode()));
        return List.copyOf(plan);
    }
}
