package com.oz_coden.dust.fabric;

import net.minecraft.world.entity.ExperienceOrb;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.Vec3;

/** Dedicated server only. Count delayed scans without retaining any orb or level. */
public final class OrbRest {
    private static long skipped, grounded;

    private OrbRest() {}

    static void reset() { skipped = grounded = 0; }
    static long skipped() { return skipped; }

    static long grounded() { return grounded; }

    // Only short-circuit pure downward contact on a known full, inert floor. Refresh every fourth tick.
    public static boolean ground(ExperienceOrb orb, Vec3 velocity) {
        if (orb.getClass() != ExperienceOrb.class || orb.tickCount < 3 || ((orb.tickCount + orb.getId()) & 3) == 0
                || !orb.onGround() || !orb.verticalCollisionBelow || orb.horizontalCollision || orb.noPhysics
                || velocity.x != 0 || velocity.z != 0 || velocity.y >= 0 || velocity.y < -0.05
                || orb.isInWater() || orb.isInLava() || orb.isPassenger() || orb.isVehicle()) return false;
        var box = orb.getBoundingBox();
        var pos = orb.blockPosition();
        if (box.minY != pos.getY() || box.minX <= pos.getX() || box.maxX >= pos.getX() + 1
                || box.minZ <= pos.getZ() || box.maxZ >= pos.getZ() + 1
                || !orb.level().getBlockState(pos).is(Blocks.AIR)) return false;
        var support = orb.level().getBlockState(pos.below());
        if (!support.is(Blocks.STONE) && !support.is(Blocks.COBBLESTONE)
                && !support.is(Blocks.SMOOTH_STONE) && !support.is(Blocks.DEEPSLATE)) return false;
        grounded++;
        orb.setDeltaMovement(Vec3.ZERO);
        return true;
    }

    public static boolean skip(ExperienceOrb orb) {
        if (orb.getClass() != ExperienceOrb.class || orb.tickCount <= 1 || !orb.onGround()
                || orb.isInWater() || orb.isInLava() || orb.isPassenger() || orb.isVehicle()
                // Ground friction can leave a tiny nonzero velocity long after visible motion stops.
                || orb.getDeltaMovement().horizontalDistanceSqr() > 1.0e-8
                || Math.abs(orb.getDeltaMovement().y) > 0.05) return false;
        if (((orb.tickCount / 20 + orb.getId()) & 3) == 0) return false;
        skipped++;
        return true;
    }
}
