package com.oz_coden.dust.fabric;

import java.util.ArrayList;
import java.util.List;
import net.minecraft.world.level.levelgen.Beardifier;
import net.minecraft.world.level.levelgen.Beardifier.Rigid;
import net.minecraft.world.level.levelgen.densityfunction.DensityBuffer;
import net.minecraft.world.level.levelgen.densityfunction.DensityVolume;
import net.minecraft.world.level.levelgen.densityfunction.SamplerContext;
import net.minecraft.world.level.levelgen.structure.BoundingBox;
import net.minecraft.world.level.levelgen.structure.pools.JigsawJunction;

/** Broad-phase culling only. Minecraft still evaluates each surviving piece in its original order. */
final class BlendTiles {
    private static final int WIDTH = 4;
    private static final int HEIGHT = 8;
    private static final int RADIUS = Beardifier.BEARD_KERNEL_RADIUS;
    private static final int LIMIT = 32_000_000;

    private BlendTiles() {}

    static boolean supported(DensityVolume v, List<Rigid> pieces, List<JigsawJunction> links) {
        long count = (long) pieces.size() + links.size();
        if (count < 8 || count > 256 || v.sizeX() != 16 || v.sizeY() != 384 || v.sizeZ() != 16
                || v.stepBlockX() != 1 || v.stepBlockY() != 1 || v.stepBlockZ() != 1
                || !safe(v.minBlockX()) || !safe(v.minBlockY()) || !safe(v.minBlockZ())) return false;
        for (Rigid piece : pieces) {
            BoundingBox b = piece.box();
            if (b.getClass() != BoundingBox.class || !safe(b.minX()) || !safe(b.minY()) || !safe(b.minZ())
                    || !safe(b.maxX()) || !safe(b.maxY()) || !safe(b.maxZ())
                    || !safe((long) b.minY() + piece.groundLevelDelta())) return false;
        }
        for (JigsawJunction link : links) {
            if (link.getClass() != JigsawJunction.class || !safe(link.getSourceX())
                    || !safe(link.getSourceGroundY()) || !safe(link.getSourceZ())) return false;
        }
        return true;
    }

    private static boolean safe(long coordinate) {
        return coordinate >= -LIMIT && coordinate <= LIMIT;
    }

    /** Return the number of candidate visits removed, excluding positions outside the original bounds. */
    static long sample(Beardifier source, List<Rigid> pieces, List<JigsawJunction> links, BoundingBox box,
                       SamplerContext context, DensityBuffer out, DensityVolume v) {
        // Both lists are private to this invocation. No world state survives the return.
        var nearby = new ArrayList<Rigid>(pieces.size());
        var junctions = new ArrayList<JigsawJunction>(links.size());
        var local = new Beardifier(nearby, junctions, box);
        int count = pieces.size() + links.size();
        int x1 = Math.min(v.maxBlockX(), box.maxX());
        int y1 = Math.min(v.maxBlockY(), box.maxY());
        int z1 = Math.min(v.maxBlockZ(), box.maxZ());
        long skipped = 0;
        out.fill(0.0f);
        for (int x = Math.max(v.minBlockX(), box.minX()); x <= x1; x += WIDTH) {
            int right = Math.min(x1, x + WIDTH - 1);
            for (int z = Math.max(v.minBlockZ(), box.minZ()); z <= z1; z += WIDTH) {
                int back = Math.min(z1, z + WIDTH - 1);
                for (int y = Math.max(v.minBlockY(), box.minY()); y <= y1; y += HEIGHT) {
                    int top = Math.min(y1, y + HEIGHT - 1);
                    nearby.clear();
                    junctions.clear();
                    // All vanilla adjustments vanish beyond 12 blocks on any single axis.
                    // Include both the piece bounds and its shifted ground, even for negative offsets.
                    for (int j = 0; j < pieces.size(); j++) {
                        Rigid piece = pieces.get(j);
                        BoundingBox b = piece.box();
                        int ground = b.minY() + piece.groundLevelDelta();
                        if (Math.min(ground, b.minY()) > top + RADIUS || Math.max(b.maxY(), ground) < y - RADIUS
                                || b.minX() > right + RADIUS || b.maxX() < x - RADIUS
                                || b.minZ() > back + RADIUS || b.maxZ() < z - RADIUS) continue;
                        nearby.add(piece);
                    }
                    for (int j = 0; j < links.size(); j++) {
                        JigsawJunction link = links.get(j);
                        if (link.getSourceGroundY() > top + RADIUS || link.getSourceGroundY() < y - RADIUS
                                || link.getSourceX() > right + RADIUS || link.getSourceX() < x - RADIUS
                                || link.getSourceZ() > back + RADIUS || link.getSourceZ() < z - RADIUS) continue;
                        junctions.add(link);
                    }
                    int remaining = nearby.size() + junctions.size();
                    skipped += (long) (count - remaining) * (right - x + 1) * (back - z + 1) * (top - y + 1);
                    if (remaining == 0) continue;
                    Beardifier sampler = remaining == count ? source : local;
                    for (int i = x; i <= right; i++) {
                        for (int k = z; k <= back; k++) {
                            int dest = v.indexUnchecked(i - v.minBlockX(), y - v.minBlockY(), k - v.minBlockZ());
                            for (int h = y; h <= top; h++, dest += v.strideY()) {
                                out.set(dest, sampler.sampleValue(context, i, h, k));
                            }
                        }
                    }
                }
            }
        }
        return skipped;
    }
}
