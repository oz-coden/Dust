package com.oz_coden.dust.fabric.client;

import com.oz_coden.dust.client.BatchPlan.Mode;
import com.oz_coden.dust.client.Occlusion;
import net.minecraft.client.Minecraft;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.Vec3;

/** Overlay test voxels on the real client grid without inserting blocks into the level. */
final class TrialGrid implements Occlusion.Grid {
    final Occlusion test = new Occlusion();
    private final Minecraft client;
    private final ScreenWall screen;
    private final Mode mode;
    private final WorldOcclusion world = new WorldOcclusion();
    private long hidden, reads, hits, reused, grouped, resting;

    TrialGrid(Minecraft client, ScreenWall screen, Mode mode) {
        this.client = client;
        this.screen = screen;
        this.mode = mode;
    }

    void begin(Vec3 eye) {
        world.begin(client.level, eye, WorldOcclusion.Mode.ON, false);
        boolean cache = mode != Mode.SWEEP_SCAN && mode != Mode.OPEN_SCAN && mode != Mode.HALF_SCAN && mode != Mode.WALL_SCAN;
        boolean auto = mode.name().endsWith("_AUTO");
        boolean smart = mode.name().endsWith("_SMART");
        test.begin(eye.x, eye.y, eye.z, cache, auto || smart || mode.name().endsWith("_REST"),
                auto || mode.name().endsWith("_GROUP"), smart || mode.name().endsWith("_PLANE"));
    }

    @Override
    public boolean opaque(int x, int y, int z) {
        if (screen == null || !screen.contains(x, y, z)) return world.opaque(x, y, z);
        // The two leaf policies share a stone proxy to isolate the decision, not leaf shading.
        return switch (mode) {
            case LEAF_CLEAR, LEAF_OPAQUE -> WorldOcclusion.blocker(Blocks.OAK_LEAVES.defaultBlockState(),
                    mode == Mode.LEAF_OPAQUE);
            default -> WorldOcclusion.blocker(Blocks.STONE.defaultBlockState(), false);
        };
    }

    void record() {
        hidden += test.hidden();
        reads += test.reads();
        grouped += test.groupHits();
        if (test.sleeping()) resting++;
        hits += test.hits();
        reused += test.reused();
    }

    double hidden(int frames) { return (double) hidden / frames; }

    void appendAuto(StringBuilder csv, int frames) {
        csv.append(',').append((double) grouped / frames).append(',').append(resting);
    }

    void append(StringBuilder csv, int frames) {
        for (long total : new long[]{reads, hits, reused}) csv.append(',').append((double) total / frames);
    }
}
