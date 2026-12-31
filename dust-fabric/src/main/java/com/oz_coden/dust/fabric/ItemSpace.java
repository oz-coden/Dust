package com.oz_coden.dust.fabric;

import com.oz_coden.dust.minecraft.SectionStamp;
import com.oz_coden.dust.server.ServerPolicy;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.shapes.CollisionContext;

/** A positive block-only proof. Never cache entity contact, velocity, fluid height or border state. */
public final class ItemSpace {
    public interface Member {
        ItemSpace dust$space();
    }

    private static long hits;
    static long hits() { return hits; }
    static void reset() { hits = 0; }

    private Object stamp;
    private int x0, y0, z0, x1, y1, z1;
    private boolean wet;

    private static boolean eligible(ItemEntity item, boolean water, ServerPolicy.Items policy) {
        return water ? policy.water() : policy.cellCache() && item.onGround()
                && item.getDeltaMovement().horizontalDistanceSqr() == 0;
    }

    public boolean clear(ServerLevel level, ItemEntity item, AABB box, ServerPolicy.Items policy) {
        boolean water = item.isInWater();
        return eligible(item, water, policy) && level.getServer().isSameThread() && prove(level, item, box, water);
    }

    static boolean cached(Member member, ServerLevel level, ItemEntity item, AABB box, ServerPolicy.Items policy) {
        boolean water = item.isInWater();
        // Allocate only on the first eligible query. A moving or flying drop usually cannot reuse a dry proof.
        return eligible(item, water, policy) && level.getServer().isSameThread()
                && member.dust$space().prove(level, item, box, water);
    }

    private boolean prove(ServerLevel level, ItemEntity item, AABB box, boolean water) {
        int x = Mth.floor(box.minX - 1.0E-7), y = Mth.floor(box.minY - 1.0E-7), z = Mth.floor(box.minZ - 1.0E-7);
        int a = Mth.floor(box.maxX + 1.0E-7), b = Mth.floor(box.maxY + 1.0E-7), c = Mth.floor(box.maxZ + 1.0E-7);
        if (!inside(x, a) || !inside(y, b) || !inside(z, c)
                || level.isOutsideBuildHeight(y - 1) || level.isOutsideBuildHeight(b + 1)) return false;
        var chunk = level.getChunkForCollisions(x >> 4, z >> 4);
        if (!(chunk instanceof LevelChunk loaded) || chunk.getClass() != LevelChunk.class) return false;
        var section = loaded.getSection(loaded.getSectionIndex(y));
        if (!(section instanceof SectionStamp token)) return false;
        Object current = token.dust$stamp();
        if (current == stamp && water == wet && x == x0 && y == y0 && z == z0
                && a == x1 && b == y1 && c == z1) {
            hits++;
            return true;
        }

        var pos = new BlockPos.MutableBlockPos();
        for (int i = x - 1; i <= a + 1; i++) {
            for (int j = y - 1; j <= b + 1; j++) {
                for (int k = z - 1; k <= c + 1; k++) {
                    int edges = (i < x || i > a ? 1 : 0) + (j < y || j > b ? 1 : 0) + (k < z || k > c ? 1 : 0);
                    if (edges == 3) continue;
                    var state = section.getBlockState(i & 15, j & 15, k & 15);
                    if (edges == 0) {
                        if (state == Blocks.AIR.defaultBlockState()) continue;
                        if (!water || !state.is(Blocks.WATER)
                                || !state.getCollisionShape(level, pos.set(i, j, k), CollisionContext.of(item)).isEmpty()) {
                            return false;
                        }
                    } else if (edges == 1 ? state.hasLargeCollisionShape() : state.is(Blocks.MOVING_PISTON)) {
                        return false;
                    }
                }
            }
        }
        if (current != token.dust$stamp()) return false;
        stamp = current;
        wet = water;
        x0 = x; y0 = y; z0 = z; x1 = a; y1 = b; z1 = c;
        return true;
    }

    private static boolean inside(int min, int max) {
        return min > -30_000_000 && max < 30_000_000 && min <= max && max - min <= 1
                && ((min - 1) >> 4) == ((max + 1) >> 4);
    }
}
