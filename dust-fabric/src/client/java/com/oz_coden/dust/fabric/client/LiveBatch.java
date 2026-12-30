package com.oz_coden.dust.fabric.client;

import com.mojang.blaze3d.platform.FramerateLimitTracker.FramerateThrottleReason;
import com.oz_coden.dust.client.FrameSamples;
import java.io.IOException;
import net.fabricmc.fabric.api.client.command.v2.FabricClientCommandSource;
import net.minecraft.client.Camera;
import net.minecraft.network.chat.Component;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;

/** Fixed viewpoint. Measure the two vanilla extraction loops, including any culling work. */
final class LiveBatch {
    private enum Policy { STANDARD, SCAN, CACHE, LEAVES }
    private static final Policy[] ORDER = {Policy.STANDARD, Policy.SCAN, Policy.CACHE, Policy.LEAVES,
            Policy.LEAVES, Policy.CACHE, Policy.SCAN, Policy.STANDARD};

    private final FabricClientCommandSource source;
    private final String settings;
    private final FrameSamples samples = new FrameSamples();
    private final StringBuilder csv = new StringBuilder("pass,mode,frames,p50_ns,p95_ns,p99_ns,"
            + "extract_p50_ns,extract_p95_ns,tested,hidden,reads,hits,reused\n");
    private final long[] totals = new long[5];
    private int index;
    private long start, previous, before, work;
    private Vec3 eye;
    private float yaw, pitch;

    LiveBatch(FabricClientCommandSource source) {
        this.source = source;
        settings = BatchRun.settings(source, 7, false) + "live=true\n";
    }

    WorldOcclusion begin(Camera camera, WorldOcclusion view) {
        before = System.nanoTime();
        if (ORDER[index] == Policy.STANDARD) return null;
        var mode = ORDER[index] == Policy.LEAVES ? WorldOcclusion.Mode.LEAVES : WorldOcclusion.Mode.ON;
        view.begin(source.getLevel(), camera.position(), mode, ORDER[index] != Policy.SCAN);
        return view;
    }

    void end() {
        if (before != 0) work = System.nanoTime() - before;
    }

    boolean finishFrame(WorldOcclusion view, Vec3 pos, float yRot, float xRot) throws IOException {
        var mc = source.getClient();
        if (eye == null && mc.gui.screen() != null) return false;
        if (before == 0 || work <= 0 || mc.level != source.getLevel() || mc.isPaused() || !mc.isWindowActive()
                || mc.gui.screen() != null || mc.getCameraEntity() != source.getPlayer()
                || source.getPlayer().isSpectator() || !mc.options.getCameraType().isFirstPerson()
                || mc.getFramerateLimitTracker().getThrottleReason() != FramerateThrottleReason.NONE) {
            return stop("Stay in first person, outside spectator mode, with the window focused and no idle limit.");
        }
        if (eye == null) {
            eye = pos;
            yaw = yRot;
            pitch = xRot;
        }
        if (eye.distanceToSqr(pos) > 0.0025 || Math.abs(Mth.wrapDegrees(yaw - yRot)) > 1
                || Math.abs(pitch - xRot) > 1) return stop("Keep the camera still.");
        long now = System.nanoTime();
        if (start == 0) start = now;
        if (previous != 0) {
            samples.record(now - previous, work);
            if (ORDER[index] != Policy.STANDARD) {
                var c = view.counters();
                totals[0] += c.tested();
                totals[1] += c.hidden();
                totals[2] += c.reads();
                totals[3] += c.hits();
                totals[4] += c.reused();
            }
        }
        before = work = 0;
        previous = now - start >= 1_000_000_000L ? now : 0;
        if (now - start < 3_000_000_000L) return false;
        if (samples.size() == 0 || !settings.equals(BatchRun.settings(source, 7, false) + "live=true\n")) {
            return stop("Insufficient frames or settings changed.");
        }
        csv.append(index < 4 ? 1 : 2).append(',').append(ORDER[index]).append(',').append(samples.size())
                .append(',').append(samples.percentile(false, 50)).append(',').append(samples.percentile(false, 95))
                .append(',').append(samples.percentile(false, 99)).append(',').append(samples.percentile(true, 50))
                .append(',').append(samples.percentile(true, 95));
        for (long total : totals) csv.append(',').append((double) total / samples.size());
        csv.append('\n');
        if (++index == ORDER.length) {
            BatchRun.save(7, csv, settings, source);
            return true;
        }
        start = previous = 0;
        samples.clear();
        java.util.Arrays.fill(totals, 0);
        return false;
    }

    boolean stop(String text) {
        source.sendError(Component.literal("Dust | Live batch cancelled. " + text));
        return true;
    }
}
