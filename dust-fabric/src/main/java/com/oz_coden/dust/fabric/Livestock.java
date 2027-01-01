package com.oz_coden.dust.fabric;

import com.oz_coden.dust.server.ServerCadence;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.animal.Animal;
import net.minecraft.world.entity.animal.cow.Cow;
import net.minecraft.world.entity.animal.chicken.Chicken;
import net.minecraft.world.entity.animal.turtle.Turtle;
import net.minecraft.world.entity.animal.pig.Pig;
import net.minecraft.world.entity.animal.sheep.Sheep;
import net.minecraft.world.entity.vehicle.boat.Boat;

/** Explicit behavioral experiment. Don't cache enclosure state across block changes. */
public final class Livestock {
    private Livestock() {}

    public static boolean pause(Mob mob) {
        var options = ServerOptions.get();
        var policy = options.mobs();
        if (options.passenger() == 1 && policy.inactive() == 1
                && options.distant() == 1 && options.confined() == 1) return false;
        if (mob.isPassenger()) {
            return options.passenger() > 1 && !due(mob, options.passenger())
                    && mob.getVehicle() instanceof Boat && eligible(mob);
        }
        if (policy.inactive() > 1 && inactive(mob, policy.range(), policy.inactive())) return true;
        if (options.distant() == 1 && options.confined() == 1) return false;
        if (!eligible(mob) || !(mob.level() instanceof ServerLevel level)) return false;
        if (options.distant() > 1 && EntityCadence.unobserved(level, mob)) {
            return !due(mob, options.distant());
        }
        return options.confined() > 1 && !due(mob, options.confined()) && enclosed((Animal) mob);
    }

    public static boolean pausePush(Mob mob) {
        int period = ServerOptions.get().push();
        return period > 1 && !due(mob, period) && !mob.isPassenger() && eligible(mob)
                && mob.level() instanceof ServerLevel level && EntityCadence.unobserved(level, mob);
    }

    private static boolean due(Mob mob, int period) {
        return ServerCadence.due(mob.tickCount + mob.getId(), period);
    }

    static boolean inactive(Mob mob, int range, int every) {
        if (every <= 1 || mob.hurtTime > 0 || !mob.onGround() || due(mob, every)
                || !(mob.getDeltaMovement().horizontalDistanceSqr() <= 1.0E-6)
                || !(mob.level() instanceof ServerLevel level) || nearby(level, mob, range)) return false;
        return supported(mob) && quietAnimal(mob) && mob.getNavigation().isDone();
    }

    public static long repath(Mob mob, long original) {
        var policy = ServerOptions.get().mobs();
        return policy.repath() > original && quiet(mob, policy.range()) ? policy.repath() : original;
    }

    private static boolean quiet(Mob mob, int range) {
        return supported(mob) && mob.level() instanceof ServerLevel level
                && !nearby(level, mob, range) && quietAnimal(mob);
    }

    private static boolean supported(Mob mob) {
        return ordinary(mob) || mob.getClass() == Chicken.class || mob.getClass() == Turtle.class;
    }

    private static boolean nearby(ServerLevel level, Mob mob, int range) {
        var players = level.players();
        double limit = (double) range * range;
        for (int i = 0, size = players.size(); i < size; i++) {
            if (players.get(i).distanceToSqr(mob) <= limit) return true;
        }
        return false;
    }

    private static boolean quietAnimal(Mob mob) {
        if (mob.tickCount < 40 || mob.hurtTime > 0 || mob.isPassenger()) return false;
        var animal = (Animal) mob;
        if (!safe(animal) || mob.isInPowderSnow || mob.isFreezing()
                || !mob.getActiveEffects().isEmpty() || mob.hasCustomName()
                || mob instanceof Turtle turtle && turtle.hasEgg()) return false;
        return true;
    }

    private static boolean ordinary(Mob mob) {
        return mob.getClass() == Pig.class || mob.getClass() == Cow.class || mob.getClass() == Sheep.class;
    }

    private static boolean eligible(Mob mob) {
        return ordinary(mob) && safe((Animal) mob);
    }

    private static boolean safe(Animal animal) {
        if (!animal.isAlive() || animal.isBaby() || animal.isInLove() || animal.isLeashed()
                || animal.isVehicle() || animal.hurtTime > 0 || animal.isOnFire()
                || animal.isInWater() || animal.isInLava() || animal.getTarget() != null
                || animal.getLastHurtByMob() != null) return false;
        return true;
    }

    private static boolean enclosed(Animal animal) {
        if (!animal.onGround() || animal.getDeltaMovement().horizontalDistanceSqr() > 1.0E-6
                || !(animal.level() instanceof ServerLevel level)) return false;
        BlockPos pos = animal.blockPosition();
        int x = pos.getX() & 15, z = pos.getZ() & 15;
        if (x == 0 || x == 15 || z == 0 || z == 15) return false;
        return wall(level, pos.north()) && wall(level, pos.south())
                && wall(level, pos.east()) && wall(level, pos.west());
    }

    private static boolean wall(ServerLevel level, BlockPos pos) {
        BlockPos top = pos.above();
        return level.getBlockState(pos).isCollisionShapeFullBlock(level, pos)
                && level.getBlockState(top).isCollisionShapeFullBlock(level, top);
    }
}
