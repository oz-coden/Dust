package com.oz_coden.dust.fabric.client;

import com.oz_coden.dust.client.BatchPlan;
import com.oz_coden.dust.client.BatchPlan.Scene;
import com.oz_coden.dust.client.FrameSamples;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.List;
import java.util.zip.ZipEntry;
import java.util.zip.ZipOutputStream;
import net.fabricmc.fabric.api.client.command.v2.FabricClientCommandSource;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.client.renderer.state.level.LevelRenderState;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.component.DataComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.util.Mth;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.phys.Vec3;

/** Measure one preceding frame at a time. Exclude wall construction and scene transitions. */
final class BatchRun {
    private final FabricClientCommandSource source;
    private final List<Scene> plan;
    private final ItemStack map;
    private final FrameSamples samples = new FrameSamples();
    private final StringBuilder csv = new StringBuilder(
            "pass,scene,distance,reduced,objects,frames,p50_ns,p95_ns,p99_ns,extract_p50_ns,extract_p95_ns\n");
    private Vec3 origin;
    private BlockPos anchor;
    private float yaw;
    private float pitch;
    private String settings;
    private int index;
    private DisplayWall wall;
    private long start;
    private long previous;
    private long cost;

    BatchRun(FabricClientCommandSource source) {
        this.source = source;
        var held = source.getPlayer().getOffhandItem();
        var id = held.get(DataComponents.MAP_ID);
        map = held.is(Items.FILLED_MAP) && id != null && source.getLevel().getMapData(id) != null
                ? held.copy() : ItemStack.EMPTY;
        plan = BatchPlan.scenes(!map.isEmpty());
    }

    void message(String text) { source.sendFeedback(Component.literal("Dust | " + text)); }

    private String settings() {
        var mc = source.getClient();
        var window = mc.getWindow();
        return "Batch 4 / 26.4.1\nwidth=" + window.getWidth() + "\nheight=" + window.getHeight()
                + "\nfov=" + mc.options.fov().get() + "\nvsync=" + mc.options.enableVsync().get()
                + "\nrenderDistance=" + mc.options.getEffectiveRenderDistance()
                + "\nlimit=" + mc.options.framerateLimit().get() + "\nmap=" + !map.isEmpty() + "\n";
    }

    boolean frame(LevelRenderState level) throws IOException {
        var mc = source.getClient();
        if (mc.gui.screen() != null && origin == null) return false;
        if (mc.level != source.getLevel() || mc.isPaused() || !mc.isWindowActive() || mc.gui.screen() != null
                || mc.getCameraEntity() != source.getPlayer() || !mc.options.getCameraType().isFirstPerson()) {
            message("Cancelled. Stay in first person with the game focused.");
            return true;
        }
        var camera = level.cameraRenderState;
        var look = Direction.fromYRot(camera.yRot);
        if (origin == null) {
            if (Math.abs(Mth.wrapDegrees(camera.yRot - look.toYRot())) > 8 || Math.abs(camera.xRot) > 8) {
                message("Look horizontally along a cardinal direction (within 8 degrees) and retry.");
                return true;
            }
            anchor = camera.blockPos.immutable();
            var right = look.getClockWise();
            var low = anchor.relative(right, -5).below(3);
            var high = anchor.relative(look, 25).relative(right, 4).above(2);
            for (var pos : BlockPos.betweenClosed(low, high)) {
                if (!mc.level.isInsideBuildHeight(pos) || !mc.level.isEmptyBlock(pos)) {
                    message("Obstruction. Fly above flat ground with 30 clear blocks ahead, then retry.");
                    return true;
                }
            }
            origin = camera.pos;
            yaw = camera.yRot;
            pitch = camera.xRot;
            settings = settings();
        }
        if (origin.distanceToSqr(camera.pos) > 0.04 || Math.abs(Mth.wrapDegrees(yaw - camera.yRot)) > 2
                || Math.abs(pitch - camera.xRot) > 2) {
            message("Cancelled. Keep the camera still.");
            return true;
        }
        var scene = plan.get(index);
        if (wall == null) {
            wall = new DisplayWall(mc, anchor, look, scene, map);
            start = System.nanoTime();
            previous = 0;
        }
        long now = System.nanoTime();
        if (previous != 0) samples.record(now - previous, cost);
        if (now - start >= 3_000_000_000L) {
            if (samples.size() == 0 || !settings.equals(settings())) {
                message("Cancelled. Insufficient frames or settings changed.");
                return true;
            }
            csv.append(scene.pass()).append(',').append(scene.kind()).append(',').append(scene.distance())
                    .append(',').append(scene.reduced()).append(',').append(wall.size()).append(',').append(samples.size())
                    .append(',').append(samples.percentile(false, 50)).append(',').append(samples.percentile(false, 95))
                    .append(',').append(samples.percentile(false, 99)).append(',').append(samples.percentile(true, 50))
                    .append(',').append(samples.percentile(true, 95)).append('\n');
            samples.clear();
            wall = null;
            if (++index < plan.size()) return false;
            save();
            return true;
        }
        previous = now - start >= 1_000_000_000L ? now : 0;
        long before = System.nanoTime();
        wall.extract(mc, level, scene.reduced());
        cost = System.nanoTime() - before;
        return false;
    }

    private void save() throws IOException {
        var directory = FabricLoader.getInstance().getGameDir().resolve("dust-results");
        Files.createDirectories(directory);
        var file = Files.createTempFile(directory, "Dust-Batch4-", ".zip");
        try (var out = new ZipOutputStream(Files.newOutputStream(file))) {
            out.putNextEntry(new ZipEntry("frames.csv"));
            out.write(csv.toString().getBytes(StandardCharsets.UTF_8));
            out.putNextEntry(new ZipEntry("settings.txt"));
            out.write(settings.getBytes(StandardCharsets.UTF_8));
        }
        message("Complete. dust-results/" + file.getFileName());
    }
}
