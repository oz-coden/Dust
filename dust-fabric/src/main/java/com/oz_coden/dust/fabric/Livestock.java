package com.oz_coden.dust.fabric;

import com.oz_coden.dust.server.ServerCadence;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.animal.Animal;
import net.minecraft.world.entity.animal.cow.Cow;
import net.minecraft.world.entity.animal.pig.Pig;
import net.minecraft.world.entity.animal.sheep.Sheep;
import net.minecraft.world.entity.vehicle.boat.Boat;

/** Explicit behavioral experiment. Don't cache enclosure state across block changes. */
public final class Livestock {
    private Livestock() {}

    public static boolean pause(Mob mob) {
        var options = ServerOptions.get();
        if (mob.isPassenger()) {
            return options.passenger() > 1 && !due(mob, options.passenger())
                    && mob.getVehicle() instanceof Boat && eligible(mob);
        }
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

    private static boolean eligible(Mob mob) {
        if (mob.getClass() != Pig.class && mob.getClass() != Cow.class && mob.getClass() != Sheep.class) return false;
        Animal animal = (Animal) mob;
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
