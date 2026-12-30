package com.oz_coden.dust.fabric;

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
        ServerOptions options = ServerOptions.get();
        int period = mob.isPassenger() ? options.passenger() : options.confined();
        if (period == 1 || (mob.tickCount + mob.getId()) % period == 0) return false;
        if (mob.getClass() != Pig.class && mob.getClass() != Cow.class && mob.getClass() != Sheep.class) return false;
        Animal animal = (Animal) mob;
        if (!animal.isAlive() || animal.isBaby() || animal.isInLove() || animal.isLeashed()
                || animal.isVehicle() || animal.hurtTime > 0 || animal.isOnFire()
                || animal.isInWater() || animal.isInLava() || animal.getTarget() != null
                || animal.getLastHurtByMob() != null) return false;
        if (animal.isPassenger()) return animal.getVehicle() instanceof Boat;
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
