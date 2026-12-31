package com.oz_coden.dust.fabric;

import com.oz_coden.dust.server.FeatureTrial;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.level.pathfinder.PathType;
import net.minecraft.world.level.pathfinder.PathfindingContext;
import net.minecraft.world.level.pathfinder.WalkNodeEvaluator;

/** A single column of at most two cells. Minecraft still owns terrain queries and caching. */
public final class WalkColumns {
    private WalkColumns() {}

    public static PathType resolve(WalkNodeEvaluator evaluator, PathfindingContext context, Mob mob,
                                   int x, int y, int z, int height) {
        var session = FeatureTrial.WALK.active();
        if (session == null) return evaluator.getPathTypeOfMob(context, x, y, z, mob);
        PathType bottom = evaluator.getPathType(context, x, y, z);
        PathType top = height == 1 ? bottom : evaluator.getPathType(context, x, y + 1, z);
        PathType result = classify(bottom, top, mob);
        if (result == null) {
            session.fallback();
            return evaluator.getPathTypeOfMob(context, x, y, z, mob);
        }
        session.record(height);
        if (!session.verifying()) return result;
        PathType reference = evaluator.getPathTypeOfMob(context, x, y, z, mob);
        if (result != reference) session.mismatch();
        return reference;
    }

    private static boolean special(PathType type) {
        return type == PathType.RAIL || type == PathType.DOOR_OPEN || type == PathType.DOOR_WOOD_CLOSED;
    }

    static PathType classify(PathType bottom, PathType top, Mob mob) {
        // The original routine handles door capabilities and the rail under the mob.
        if (special(bottom) || special(top)) return null;
        if (bottom == top) return bottom;
        if (bottom == PathType.FENCE || top == PathType.FENCE) return PathType.FENCE;
        if (bottom == PathType.UNPASSABLE_RAIL || top == PathType.UNPASSABLE_RAIL) return PathType.UNPASSABLE_RAIL;

        // Match EnumSet order, including the first negative malus and ties on the last maximum.
        PathType first = bottom.ordinal() < top.ordinal() ? bottom : top;
        PathType second = first == bottom ? top : bottom;
        PathType best = PathType.BLOCKED;
        float cost = mob.getPathfindingMalus(best);
        float a = mob.getPathfindingMalus(first);
        if (a < 0) return first;
        if (a >= cost) {
            best = first;
            cost = a;
        }
        float b = mob.getPathfindingMalus(second);
        if (b < 0) return second;
        if (b >= cost) {
            best = second;
            cost = b;
        }
        return bottom == PathType.OPEN && cost == 0 ? PathType.OPEN : best;
    }
}
