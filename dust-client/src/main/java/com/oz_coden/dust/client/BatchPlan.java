package com.oz_coden.dust.client;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/** One warm pass in each order. Repeated cases use the same input and distance. */
public final class BatchPlan {
    public enum Kind {
        BASELINE, EMPTY_FRAME, ITEM, GLOW_ITEM, BLOCK, BLANK_SIGN, TEXT, GLOW_TEXT,
        CHEST, STAND, EQUIPPED, MAP
    }

    public record Scene(int pass, Kind kind, int distance, boolean reduced) {}

    private BatchPlan() {}

    public static boolean reduce(boolean enabled, boolean map, double distanceSquared) {
        return enabled && !map && distanceSquared > 16 * 16;
    }

    public static List<Scene> scenes(boolean map) {
        var plan = new ArrayList<Scene>();
        for (Kind kind : Kind.values()) {
            if (kind != Kind.MAP || map) plan.add(new Scene(1, kind, 10, false));
        }
        for (Kind kind : List.of(Kind.GLOW_ITEM, Kind.GLOW_TEXT, Kind.BLOCK)) {
            plan.add(new Scene(1, kind, 24, false));
            plan.add(new Scene(1, kind, 24, true));
        }
        var reverse = new ArrayList<>(plan);
        Collections.reverse(reverse);
        for (var scene : reverse) plan.add(new Scene(2, scene.kind(), scene.distance(), scene.reduced()));
        return List.copyOf(plan);
    }
}
