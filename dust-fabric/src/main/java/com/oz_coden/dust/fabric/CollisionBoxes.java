package com.oz_coden.dust.fabric;

import java.util.ArrayList;
import java.util.List;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

/** Two local shortcuts in Entity. No collision result is reused across calls. */
public final class CollisionBoxes {
    private static final Class<?> IMMUTABLE = List.of(0).getClass();

    private CollisionBoxes() {}

    public static boolean reusable(AABB box, Vec3 delta) {
        return box.getClass() == AABB.class && delta.getClass() == Vec3.class
                && delta.x == 0 && delta.y == 0 && delta.z == 0
                && safe(box.minX) && safe(box.minY) && safe(box.minZ)
                && safe(box.maxX) && safe(box.maxY) && safe(box.maxZ);
    }

    // Adding +0.0 can change the raw bits of -0.0.
    private static boolean safe(double value) {
        return Double.isFinite(value) && Double.doubleToRawLongBits(value) != Long.MIN_VALUE;
    }

    public static boolean intersects(AABB box, Vec3 motion, List<AABB> targets) {
        var session = FeatureTrial.COLLISIONS.active();
        if (session == null) return box.collidedAlongVector(motion, targets);
        Class<?> type = targets.getClass();
        if ((type != IMMUTABLE && type != ArrayList.class) || targets.size() != 1
                || box.getClass() != AABB.class || motion.getClass() != Vec3.class
                || targets.getFirst().getClass() != AABB.class) {
            if (session.verifying()) session.fallback();
            return box.collidedAlongVector(motion, targets);
        }
        boolean result = single(box, motion, targets.getFirst());
        if (!session.verifying()) return result;
        session.record(0);
        boolean original = box.collidedAlongVector(motion, targets);
        if (result != original) session.mismatch();
        return original;
    }

    private static boolean single(AABB box, Vec3 motion, AABB target) {
        // Match AABB.getCenter and collidedAlongVector including the half-open faces.
        double x = box.minX + .5 * (box.maxX - box.minX);
        double y = box.minY + .5 * (box.maxY - box.minY);
        double z = box.minZ + .5 * (box.maxZ - box.minZ);
        double ex = x + motion.x, ey = y + motion.y, ez = z + motion.z;
        var expanded = target.inflate(box.getXsize() * .5 - 1.0e-7,
                box.getYsize() * .5 - 1.0e-7, box.getZsize() * .5 - 1.0e-7);
        return expanded.contains(ex, ey, ez) || expanded.contains(x, y, z)
                || expanded.clip(new Vec3(x, y, z), new Vec3(ex, ey, ez)).isPresent();
    }
}
