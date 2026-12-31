package com.oz_coden.dust.fabric.client;

import com.mojang.blaze3d.platform.FramerateLimitTracker.FramerateThrottleReason;
import com.oz_coden.dust.client.BatchPlan;
import com.oz_coden.dust.client.BatchPlan.Mode;
import com.oz_coden.dust.client.BatchPlan.Scene;
import com.oz_coden.dust.client.FrameSamples;
import com.oz_coden.dust.client.DetailPolicy.Frame;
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
    private final int number;
    private final StringBuilder csv;
    private Frame detail = Frame.VANILLA;
    private boolean cacheBorder, hideBorder;
    private int borderHits, previousBorders;
    private long sampledBorders;

    boolean cacheBorder() { return cacheBorder; }
    boolean hideBorder() { return hideBorder; }
    void borderHit() { borderHits++; }

    private int flattened;
    private int previousFlat;
    private long sampledFlat;

    Frame frameDetail() { return detail; }
    void flattened() { flattened++; }

    private boolean skipModels;
    private boolean cacheModels;
    private int modelHits;
    private int previousHits;
    private long sampledHits;

    boolean cacheModels() { return cacheModels; }
    void modelHit() { modelHits++; }

    boolean hasMap() { return !map.isEmpty(); }
    int number() { return number; }
    boolean skipModels() { return skipModels; }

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
    private int prepared;
    private int submitted;

    BatchRun(FabricClientCommandSource source, int number) {
        this.number = number;
        csv = new StringBuilder("pass,scene,distance,").append(number == 4 ? "reduced" : "mode")
                .append(",objects,frames,p50_ns,p95_ns,p99_ns,extract_p50_ns,extract_p95_ns")
                .append(number >= 6 ? ",prepared,submitted" : "")
                .append(number >= 7 ? ",reads,hits,reused" : "")
                .append(number >= 8 ? ",grouped,resting" : "")
                .append(number == 11 ? ",virtual_hidden" : "").append(number >= 12 ? ",model_hits" : "")
                .append(number >= 13 ? ",flat_icons,borders,contents" : "")
                .append(number >= 14 ? ",border_hits" : "").append('\n');
        this.source = source;
        var held = source.getPlayer().getOffhandItem();
        var id = held.get(DataComponents.MAP_ID);
        map = (number < 8 || number == 15) && held.is(Items.FILLED_MAP) && id != null && source.getLevel().getMapData(id) != null
                ? held.copy() : ItemStack.EMPTY;
        plan = switch (number) {
            case 4 -> BatchPlan.scenes(!map.isEmpty());
            case 5 -> BatchPlan.batch5();
            case 15 -> BatchPlan.batch15(!map.isEmpty());
            case 14 -> BatchPlan.batch14();
            case 13 -> BatchPlan.batch13();
            case 12 -> BatchPlan.batch12();
            case 11 -> BatchPlan.batch11();
            case 10 -> BatchPlan.batch10();
            case 9 -> BatchPlan.batch9();
            case 8 -> BatchPlan.batch8();
            case 7 -> BatchPlan.batch7(!map.isEmpty());
            case 6 -> BatchPlan.batch6(!map.isEmpty());
            default -> throw new IllegalArgumentException("Unknown batch");
        };
    }

    void message(String text) { source.sendFeedback(Component.literal("Dust | " + text)); }

    private String settings() { return settings(source, number, !map.isEmpty()); }

    static String settings(FabricClientCommandSource source, int number, boolean hasMap) {
        var mc = source.getClient();
        var window = mc.getWindow();
        return "Batch " + number + " / 26.4.1\nwidth=" + window.getWidth() + "\nheight=" + window.getHeight()
                + "\nfov=" + mc.options.fov().get() + "\nvsync=" + mc.options.enableVsync().get()
                + "\nrenderDistance=" + mc.options.getEffectiveRenderDistance()
                + "\nlimit=" + mc.options.framerateLimit().get() + "\nidle=" + mc.options.inactivityFpsLimit().get()
                + "\nmap=" + hasMap + "\n"
                + (number >= 6 ? "cutoutLeaves=" + mc.options.cutoutLeaves().get() + "\n" : "");
    }

    boolean frame(LevelRenderState level) throws IOException {
        var mc = source.getClient();
        if (mc.gui.screen() != null && origin == null) return false;
        if (mc.level != source.getLevel() || mc.isPaused() || !mc.isWindowActive() || mc.gui.screen() != null
                || mc.getCameraEntity() != source.getPlayer() || !mc.options.getCameraType().isFirstPerson()) {
            message("Cancelled. Stay in first person with the game focused.");
            return true;
        }
        if (mc.getFramerateLimitTracker().getThrottleReason() != FramerateThrottleReason.NONE) {
            message("Cancelled. Set Video Settings > Reduce FPS When to Minimized and retry.");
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
        if (previous != 0) {
            samples.record(now - previous, cost);
            sampledHits += previousHits;
            sampledFlat += previousFlat;
            sampledBorders += previousBorders;
            if (wall.trial() != null) wall.trial().record();
        }
        if (now - start >= 3_000_000_000L) {
            if (samples.size() == 0 || !settings.equals(settings())) {
                message("Cancelled. Insufficient frames or settings changed.");
                return true;
            }
            csv.append(scene.pass()).append(',').append(scene.kind()).append(',').append(scene.distance())
                    .append(',').append(number == 4 ? Boolean.toString(scene.reduced()) : scene.mode().name()).append(',').append(wall.size()).append(',').append(samples.size())
                    .append(',').append(samples.percentile(false, 50)).append(',').append(samples.percentile(false, 95))
                    .append(',').append(samples.percentile(false, 99)).append(',').append(samples.percentile(true, 50))
                    .append(',').append(samples.percentile(true, 95));
            if (number >= 6) csv.append(',').append(prepared).append(',').append(submitted);
            if (number >= 7) {
                if (wall.trial() == null) csv.append(",0,0,0");
                else wall.trial().append(csv, samples.size());
                if (number >= 8) {
                    if (wall.trial() == null) csv.append(",0,0");
                    else wall.trial().appendAuto(csv, samples.size());
                }
            }
            if (number >= 12) csv.append(',').append(sampledHits);
            if (number >= 13) csv.append(',').append(sampledFlat).append(',').append(wall.borders())
                    .append(',').append(wall.contents());
            if (number >= 14) csv.append(',').append(sampledBorders);
            if (number == 11) csv.append(',').append(wall.trial() == null ? 0 : wall.trial().hidden(samples.size()));
            csv.append('\n');
            samples.clear();
            sampledHits = sampledFlat = sampledBorders = 0;
            wall = null;
            if (++index < plan.size()) return false;
            save();
            return true;
        }
        previous = now - start >= 1_000_000_000L ? now : 0;
        long before = System.nanoTime();
        // Scope the early filter to this wall, never to ordinary world extraction during a run.
        cacheModels = scene.mode() == Mode.MODEL_CACHE || scene.mode() == Mode.BOTH_CACHE;
        cacheBorder = scene.mode() == Mode.BORDER_CACHE || scene.mode() == Mode.BOTH_CACHE;
        hideBorder = scene.mode() == Mode.FLAT_ICON || (number >= 14 && scene.mode() == Mode.ICON);
        borderHits = 0;
        detail = switch (scene.mode()) {
            case FLAT, FLAT_ICON -> Frame.FLAT;
            case ICON -> Frame.ICON;
            case BORDER -> Frame.BORDER;
            default -> Frame.VANILLA;
        };
        flattened = 0;
        modelHits = 0;
        skipModels = scene.mode() == Mode.EARLY;
        try {
            wall.extract(mc, level, scene.mode());
        } finally {
            skipModels = false;
            cacheModels = cacheBorder = hideBorder = false;
            previousBorders = borderHits;
            previousHits = modelHits;
            previousFlat = flattened;
            detail = Frame.VANILLA;
        }
        cost = System.nanoTime() - before;
        if (number >= 6) {
            if (samples.size() > 0 && (prepared != wall.prepared() || submitted != wall.submitted())) {
                message("Cancelled. Visibility changed. Keep still.");
                return true;
            }
            prepared = wall.prepared();
            submitted = wall.submitted();
        }
        return false;
    }

    private void save() throws IOException {
        save(number, csv, settings, source);
    }

    static void save(int number, StringBuilder csv, String settings, FabricClientCommandSource source) throws IOException {
        var directory = FabricLoader.getInstance().getGameDir().resolve("dust-results");
        Files.createDirectories(directory);
        var file = Files.createTempFile(directory, "Dust-Batch" + number + "-", ".zip");
        try (var out = new ZipOutputStream(Files.newOutputStream(file))) {
            out.putNextEntry(new ZipEntry("frames.csv"));
            out.write(csv.toString().getBytes(StandardCharsets.UTF_8));
            out.putNextEntry(new ZipEntry("settings.txt"));
            out.write(settings.getBytes(StandardCharsets.UTF_8));
        }
        source.sendFeedback(Component.literal("Dust | Complete. dust-results/" + file.getFileName()));
    }
}
