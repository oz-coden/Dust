package com.oz_coden.dust.fabric;

import com.oz_coden.dust.monitor.TickWindow;
import java.util.Locale;
import net.fabricmc.api.DedicatedServerModInitializer;
import net.fabricmc.fabric.api.command.v2.CommandRegistrationCallback;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.minecraft.commands.Commands;
import net.minecraft.network.chat.Component;
import net.minecraft.server.permissions.PermissionCheck;
import net.minecraft.server.permissions.Permissions;

/** Dedicated-server entry point. Experiments start disabled. */
public final class DustServer implements DedicatedServerModInitializer {
    private static final int CAPACITY = 1200;
    private final TickWindow window = new TickWindow(CAPACITY);

    @Override
    public void onInitializeServer() {
        ChunkObserver.register();
        ServerLifecycleEvents.SERVER_STARTING.register(server -> resetServer());
        ServerLifecycleEvents.SERVER_STOPPED.register(server -> resetServer());
        ServerTickEvents.START_SERVER_TICK.register(server -> {
            long now = System.nanoTime();
            window.begin(now);
            SavePacing.begin(now, server.tickRateManager().nanosecondsPerTick());
            if (ChunkProfile.TIMINGS.isActive()) ChunkProfile.TICKS.begin(now);
        });
        ServerTickEvents.END_SERVER_TICK.register(server -> {
            long now = System.nanoTime();
            SavePacing.end(now);
            window.end(now, server.tickRateManager().nanosecondsPerTick());
            if (ChunkProfile.TIMINGS.isActive()) ChunkProfile.TICKS.end(now);
            ChunkProfile.TIMINGS.tick();
            EntityProfile.tick();
        });

        CommandRegistrationCallback.EVENT.register((dispatcher, context, selection) ->
                dispatcher.register(Commands.literal("dust")
                        .requires(Commands.hasPermission(new PermissionCheck.Require(Permissions.COMMANDS_ADMIN)))
                        .then(Commands.literal("status").executes(ctx -> {
                            ctx.getSource().sendSuccess(() -> Component.literal(
                                    "Dust | samples=" + window.size() + "/" + CAPACITY
                                            + " | selection=" + ChunkSelection.modeName()
                                            + " | loads=" + ChunkLoads.modeName() + " | biomes=" + BiomeUpscale.modeName()
                                            + " | noise=" + TerrainNoise.modeName() + " | palettes=" + SavePalettes.modeName()
                                            + " | blend=" + StructureBlend.modeName()
                                            + " | ranges=" + ChunkRanges.modeName()
                                            + " | paths=" + MobTrial.PATHS.modeName()
                                            + " | uniform=" + UniformPacking.modeName()
                                            + " | pacing=" + SavePacing.modeName()
                                            + " | goals=" + MobTrial.GOALS.modeName()
                                            + " | walk=" + MobTrial.WALK.modeName()), false);
                            return 1;
                        }))
                        .then(Commands.literal("stats").executes(ctx -> {
                            String report = format(window.snapshot());
                            ctx.getSource().sendSuccess(() -> Component.literal(report), false);
                            return 1;
                        }))
                        .then(ChunkProfile.command())
                        .then(EntityProfile.command())
                        .then(ChunkSelection.command())
                        .then(ChunkLoads.command())
                        .then(BiomeUpscale.command())
                        .then(TerrainNoise.command())
                        .then(SavePalettes.command())
                        .then(UniformPacking.command())
                        .then(StructureBlend.command())
                        .then(ChunkRanges.command())
                        .then(MobTrial.PATHS.command())
                        .then(MobTrial.WALK.command())
                        .then(MobTrial.GOALS.command())
                        .then(SavePacing.command())
                        .then(Commands.literal("chunks").executes(ctx -> {
                            ctx.getSource().sendSuccess(() -> Component.literal(ChunkObserver.report()), false);
                            return 1;
                        }))
                        .then(Commands.literal("reset").executes(ctx -> {
                            reset();
                            ctx.getSource().sendSuccess(() -> Component.literal("Dust | samples cleared"), false);
                            return 1;
                        }))));
    }

    private void resetServer() {
        ChunkSelection.stop();
        ChunkLoads.stop();
        BiomeUpscale.stop();
        TerrainNoise.stop();
        SavePalettes.stop();
        UniformPacking.stop();
        StructureBlend.stop();
        ChunkRanges.stop();
        MobTrial.PATHS.stop();
        MobTrial.WALK.stop();
        MobTrial.GOALS.stop();
        SavePacing.stop();
        reset();
    }

    private void reset() {
        window.clear();
        ChunkObserver.clear();
        ChunkSelection.clear();
        ChunkLoads.clear();
        BiomeUpscale.clear();
        TerrainNoise.clear();
        SavePalettes.clear();
        UniformPacking.clear();
        StructureBlend.clear();
        ChunkRanges.clear();
        MobTrial.PATHS.clear();
        MobTrial.WALK.clear();
        MobTrial.GOALS.clear();
        SavePacing.clear();
        ChunkProfile.clear();
        EntityProfile.clear();
    }

    private static String format(TickWindow.Stats s) {
        if (s.samples() == 0) return "Dust | no completed ticks";
        return String.format(Locale.ROOT,
                "Dust | samples=%d | ms p50=%.2f p95=%.2f p99=%.2f max=%.2f"
                        + " | over-period=%d | last period=%.2f ms estimated slack=%.2f ms",
                s.samples(), s.p50() / 1e6, s.p95() / 1e6, s.p99() / 1e6, s.max() / 1e6,
                s.overPeriod(), s.period() / 1e6, s.lastHeadroom() / 1e6);
    }
}
