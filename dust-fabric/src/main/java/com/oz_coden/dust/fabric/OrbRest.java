package com.oz_coden.dust.fabric;

import net.minecraft.world.entity.ExperienceOrb;

/** Dedicated server only. Count delayed scans without retaining any orb or level. */
public final class OrbRest {
    private static long skipped;

    private OrbRest() {}

    static void reset() { skipped = 0; }
    static long skipped() { return skipped; }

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
