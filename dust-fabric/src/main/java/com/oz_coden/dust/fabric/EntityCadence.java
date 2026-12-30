package com.oz_coden.dust.fabric;

import com.oz_coden.dust.server.ServerCadence;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.decoration.ArmorStand;
import net.minecraft.world.entity.decoration.ItemFrame;
import net.minecraft.world.entity.decoration.painting.Painting;

public final class EntityCadence {
    private EntityCadence() {}

    public static boolean unobserved(ServerLevel level, Entity entity) {
        if (level.getChunkSource().chunkMap.isTrackedByAnyPlayer(entity)) return false;
        for (var player : level.players()) {
            if (player.distanceToSqr(entity) <= 64 * 64) return false;
        }
        return true;
    }

    public static boolean pauseDecoration(ServerLevel level, Entity entity) {
        var options = ServerOptions.get();
        if (options.frames() == 1 && options.paintings() == 1 && options.stands() == 1) return false;
        int period;
        if (entity.getClass() == ItemFrame.class) period = options.frames();
        else if (entity.getClass() == Painting.class) period = options.paintings();
        else if (entity.getClass() == ArmorStand.class) period = options.stands();
        else return false;
        // A cancelled tick does not advance entity.tickCount. Use the level clock.
        if (period == 1 || ServerCadence.due(level.getGameTime() + entity.getId(), period)
                || !entity.isAlive() || entity.isPassenger() || entity.isVehicle() || entity.isOnFire()
                || !level.isInsideBuildHeight(entity.blockPosition())
                || entity.getDeltaMovement().lengthSqr() > 1.0E-10) return false;
        if (entity instanceof ItemFrame frame && !frame.getItem().isEmpty()) return false;
        if (entity instanceof ArmorStand stand && (!stand.isNoGravity() || stand.hurtTime > 0
                || !stand.getActiveEffects().isEmpty() || stand.isInWater() || stand.isInLava())) return false;
        return unobserved(level, entity);
    }
}
