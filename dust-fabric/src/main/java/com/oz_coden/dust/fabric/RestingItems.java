package com.oz_coden.dust.fabric;

import com.oz_coden.dust.server.FeatureTrial;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.phys.AABB;

/** A fresh proof of clear space for the block part of ItemEntity.tick's suffocation query. */
public final class RestingItems {
    private RestingItems() {}

    public static boolean noCollision(Level level, Entity entity, AABB box) {
        var session = FeatureTrial.ITEMS.active();
        if (session == null) return level.noCollision(entity, box);
        var policy = ServerOptions.get().items();
        // Water has a separate cost profile. Keep it independent of the dry density gate.
        if (policy.minimum() > 1 && !entity.isInWater() && !session.verifying()
                && (!(entity instanceof ItemCandidates.Member member) || member.dust$sparse(policy.minimum()))) {
            return level.noCollision(entity, box);
        }
        boolean useCells = ServerOptions.itemCells() && entity.getClass() == ItemEntity.class
                && entity instanceof ItemSpace.Member && level.getClass() == ServerLevel.class
                && entity.level() == level && box.getClass() == AABB.class;
        // Do not allocate per-item state for flying drops or scan the halo twice on a cache miss.
        boolean proven = useCells
                ? ItemSpace.cached((ItemSpace.Member) entity, (ServerLevel) level, (ItemEntity) entity, box, policy)
                : clear(level, entity, box);
        if (!proven) {
            if (session.verifying()) session.fallback();
            return level.noCollision(entity, box);
        }
        if (session.verifying()) {
            // Run the actual collision query once. Never invoke entity predicates twice.
            boolean blocksClear = level.noBlockCollision(entity, box, false);
            session.record(blocksClear ? 1 : 0);
            if (!blocksClear) session.mismatch();
            if (!blocksClear) return false;
        }
        return level.noEntityCollision(entity, box) && level.noBorderCollision(entity, box);
    }

    static boolean clear(Level level, Entity entity, AABB box) {
        if (entity.getClass() != ItemEntity.class || level.getClass() != ServerLevel.class
                || !entity.onGround() || entity.getDeltaMovement().horizontalDistanceSqr() != 0
                || box.getClass() != AABB.class) return false;

        // Match BlockCollisions' expanded bounds. Only handle a single interior cell
        // and a one-cell halo entirely within one already loaded chunk.
        int x = Mth.floor(box.minX - 1.0e-7);
        int y = Mth.floor(box.minY - 1.0e-7);
        int z = Mth.floor(box.minZ - 1.0e-7);
        if (!single(x, box.minX, box.maxX) || !single(y, box.minY, box.maxY)
                || !single(z, box.minZ, box.maxZ) || (x & 15) == 0 || (x & 15) == 15
                || (z & 15) == 0 || (z & 15) == 15 || level.isOutsideBuildHeight(y - 1)
                || level.isOutsideBuildHeight(y + 1)) return false;
        var chunk = level.getChunkForCollisions(x >> 4, z >> 4);
        if (chunk == null || chunk.getClass() != LevelChunk.class) return false;
        var pos = new BlockPos.MutableBlockPos(x, y, z);
        if (chunk.getBlockState(pos) != Blocks.AIR.defaultBlockState()) return false;
        // The vanilla cursor skips corners. Only large shapes on faces and
        // moving pistons on edges can cause additional shape queries.
        for (int dz = -1; dz <= 1; dz++) {
            for (int dy = -1; dy <= 1; dy++) {
                for (int dx = -1; dx <= 1; dx++) {
                    int type = Math.abs(dx) + Math.abs(dy) + Math.abs(dz);
                    if (type == 0 || type == 3) continue;
                    var state = chunk.getBlockState(pos.set(x + dx, y + dy, z + dz));
                    if (type == 1 ? state.hasLargeCollisionShape() : state.is(Blocks.MOVING_PISTON)) return false;
                }
            }
        }
        return true;
    }

    private static boolean single(int cell, double min, double max) {
        return cell >= -30_000_000 && cell < 30_000_000 && min < max && max + 1.0e-7 < cell + 1;
    }
}
