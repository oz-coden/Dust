package com.oz_coden.dust.fabric;

import com.oz_coden.dust.minecraft.SectionStamp;
import com.oz_coden.dust.server.ServerPolicy;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.chunk.LevelChunkSection;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.shapes.CollisionContext;

/** A positive block-only proof. Never cache entity contact, velocity, fluid height or border state. */
public final class ItemSpace {
    public interface Member {
        ItemSpace dust$space();
    }

    private static long hits;
    static long hits() { return hits; }
    private static long localHits;
    static long localHits() { return localHits; }
    private static long requests;
    static long requests() { return requests; }

    static void reset() { requests = hits = wetHits = localHits = 0; }

    private Object stamp, upperStamp;
    private boolean belowCeiling;
    private static long wetHits;
    static long wetHits() { return wetHits; }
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
        if (!ItemSections.interior(x, a) || !ItemSections.interior(z, c)
                || !(water ? ItemSections.bounded(y, b) : ItemSections.interior(y, b))
                || level.isOutsideBuildHeight(y - 1) || level.isOutsideBuildHeight(b + 1)) return false;
        requests++;
        var chunk = ItemSections.loaded(level, x, z);
        if (chunk == null) return false;
        int low = chunk.getSectionIndex(y - 1), high = chunk.getSectionIndex(b + 1);
        var lower = chunk.getSection(low);
        var upper = low == high ? lower : chunk.getSection(high);
        if (!(lower instanceof SectionStamp first) || !(upper instanceof SectionStamp last)) return false;
        // For a single dry column the complete scan fits the rest stamp's halo:
        // x/z ± 1 and b - 2 through b + 1 (bounded guarantees b - y <= 1).
        boolean local = !water && low == high && x == a && z == c;
        Object current = local ? first.dust$restStamp(x & 15, b & 15, z & 15) : first.dust$stamp();
        Object top = low == high ? current : last.dust$stamp();
        // Deflation is undone by the vanilla cursor's epsilon. Crossing the ceiling
        // within that epsilon changes intersection without changing the cell index.
        boolean below = water && box.maxY < b;
        if (current == stamp && top == upperStamp && water == wet && below == belowCeiling
                && x == x0 && y == y0 && z == z0 && a == x1 && b == y1 && c == z1) {
            hits++;
            if (water) wetHits++;
            if (local) localHits++;
            return true;
        }
        return refresh(level, item, lower, upper, x, y, z, a, b, c, water, below, local, current, top);
    }

    private boolean refresh(ServerLevel level, ItemEntity item, LevelChunkSection lower, LevelChunkSection upper,
                            int x, int y, int z, int a, int b, int c, boolean water, boolean below,
                            boolean local, Object current, Object top) {
        if (!scan(level, item, lower, upper, x, y, z, a, b, c, water, below)) return false;
        var first = (SectionStamp) lower;
        if (current != (local ? first.dust$restStamp(x & 15, b & 15, z & 15) : first.dust$stamp())
                || (lower != upper && top != ((SectionStamp) upper).dust$stamp())) return false;
        stamp = current;
        upperStamp = top;
        belowCeiling = below;
        wet = water;
        x0 = x; y0 = y; z0 = z; x1 = a; y1 = b; z1 = c;
        return true;
    }

    private static boolean scan(ServerLevel level, ItemEntity item, LevelChunkSection lower,
                                LevelChunkSection upper, int x, int y, int z, int a, int b, int c,
                                boolean water, boolean below) {
        var pos = water ? new BlockPos.MutableBlockPos() : null;
        for (int i = x - 1; i <= a + 1; i++) {
            for (int j = y - 1; j <= b + 1; j++) {
                var section = (j >> 4) == ((y - 1) >> 4) ? lower : upper;
                for (int k = z - 1; k <= c + 1; k++) {
                    int edges = (i < x || i > a ? 1 : 0) + (j < y || j > b ? 1 : 0) + (k < z || k > c ? 1 : 0);
                    if (edges == 3) continue;
                    var state = section.getBlockState(i & 15, j & 15, k & 15);
                    if (edges == 0) {
                        if (state == Blocks.AIR.defaultBlockState()) continue;
                        // A plain static cube above the deflated box cannot intersect it.
                        // Never generalize this to modded, contextual or moving shapes.
                        if (below && j == b && state.getBlock().getClass() == Block.class
                                && !state.getBlock().hasDynamicShape()
                                && state.getCollisionShape(level, pos.set(i, j, k)) == Shapes.block()) continue;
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
        return true;
    }
}
