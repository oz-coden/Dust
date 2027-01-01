package com.oz_coden.dust.fabric;

import com.oz_coden.dust.minecraft.SectionStamp;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.chunk.LevelChunkSection;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

/** Only the dry fluid scan and the downward block sweep can sleep. The entity always ticks. */
public final class ItemSleep {
    public interface Member {
        ItemSleep dust$sleepState();
    }

    private static Object epoch;
    private static long dry, floors, invalidated;
    private Object generation, revision;
    private int x, y, z;

    static void configure(boolean enabled) {
        epoch = enabled ? new Object() : null;
        dry = floors = invalidated = 0;
    }

    static long dryHits() { return dry; }
    static long floorHits() { return floors; }
    static long wakes() { return invalidated; }

    public static boolean dry(Entity entity, AABB box) {
        if (box == null || !eligible(entity)) return false;
        var bounds = entity.getBoundingBox();
        if (box.minX < bounds.minX || box.minY < bounds.minY || box.minZ < bounds.minZ
                || box.maxX > bounds.maxX || box.maxY > bounds.maxY || box.maxZ > bounds.maxZ) return false;
        if (!stable(entity)) return false;
        dry++;
        return true;
    }

    public static boolean supported(Entity entity, Vec3 motion, AABB box) {
        if (entity == null || !eligible(entity) || box != entity.getBoundingBox()
                || motion.x != 0 || motion.z != 0 || !(motion.y <= -0.001 && motion.y >= -0.5)
                || !stable(entity) || !entity.level().noBorderCollision(entity, box.expandTowards(motion))) return false;
        floors++;
        return true;
    }

    private static boolean eligible(Entity entity) {
        return epoch != null && entity.getClass() == ItemEntity.class && entity instanceof Member
                && entity.level().getClass() == ServerLevel.class
                && ((ServerLevel) entity.level()).getServer().isSameThread()
                && entity.onGround() && !entity.noPhysics && !entity.isPassenger()
                && !entity.isRemoved() && !entity.isInWater() && !entity.isInLava()
                && entity.getDeltaMovement().horizontalDistanceSqr() == 0;
    }

    private static boolean stable(Entity entity) {
        AABB b = entity.getBoundingBox();
        int x = Mth.floor(b.minX), y = Mth.floor(b.minY), z = Mth.floor(b.minZ);
        if (b.minY != y || !(b.maxY > y && b.maxY < y + 0.999)
                || !(b.minX > x + 0.001 && b.maxX < x + 0.999 && b.minZ > z + 0.001 && b.maxZ < z + 0.999)
                || !ItemSections.interior(x, x) || !ItemSections.interior(z, z)
                || (y & 15) < 2 || (y & 15) > 14) return false;
        var level = (ServerLevel) entity.level();
        if (level.isOutsideBuildHeight(y)) return false;
        var chunk = ItemSections.loaded(level, x, z);
        if (chunk == null) return false;
        var section = chunk.getSection(chunk.getSectionIndex(y));
        if (!(section instanceof SectionStamp token)) return false;
        return ((Member) entity).dust$sleepState().check(section, token, x, y, z);
    }

    private boolean check(LevelChunkSection section, SectionStamp token, int px, int py, int pz) {
        Object stamp = token.dust$restStamp(px & 15, py & 15, pz & 15);
        if (generation == epoch && revision == stamp && x == px && y == py && z == pz) return true;
        if (generation == epoch && revision != null) invalidated++;
        revision = null;
        if (!plain(section, px & 15, py & 15, pz & 15) || token.dust$restStamp(px & 15, py & 15, pz & 15) != stamp) return false;
        generation = epoch;
        revision = stamp;
        x = px;
        y = py;
        z = pz;
        // Run the original operation on the first observation and after every change.
        return false;
    }

    private static boolean plain(LevelChunkSection section, int x, int y, int z) {
        if (section.getBlockState(x, y, z) != Blocks.AIR.defaultBlockState()) return false;
        Block floor = section.getBlockState(x, y - 1, z).getBlock();
        if (floor != Blocks.STONE && floor != Blocks.COBBLESTONE && floor != Blocks.DIRT
                && floor != Blocks.SMOOTH_STONE && floor != Blocks.STONE_BRICKS) return false;
        for (int i = x - 1; i <= x + 1; i++) for (int j = y - 2; j <= y + 1; j++) {
            for (int k = z - 1; k <= z + 1; k++) {
                var state = section.getBlockState(i, j, k);
                if (state.hasLargeCollisionShape() || state.is(Blocks.MOVING_PISTON)) return false;
            }
        }
        return true;
    }
}
