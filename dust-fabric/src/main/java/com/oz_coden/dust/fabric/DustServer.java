package com.oz_coden.dust.fabric;

import com.mojang.brigadier.builder.LiteralArgumentBuilder;
import com.oz_coden.dust.monitor.ServerMonitor;
import java.util.List;
import java.util.function.Supplier;
import net.fabricmc.api.DedicatedServerModInitializer;
import net.fabricmc.fabric.api.command.v2.CommandRegistrationCallback;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.network.chat.Component;
import net.minecraft.server.permissions.PermissionCheck;
import net.minecraft.server.permissions.Permissions;

/** Dedicated-server entry point. Experiments start disabled. */
public final class DustServer implements DedicatedServerModInitializer {
    private static final ServerMonitor MONITOR = ChunkObserver.MONITOR;

    private record Feature(String name, Supplier<LiteralArgumentBuilder<CommandSourceStack>> command,
                           Supplier<String> mode, Runnable clear, Runnable stop) {}

    private static final List<Feature> FEATURES = List.of(
            new Feature("selection", ChunkSelection::command, ChunkSelection::modeName,
                    ChunkSelection::clear, ChunkSelection::stop),
            new Feature("loads", ChunkLoads::command, ChunkLoads::modeName,
                    ChunkLoads::clear, ChunkLoads::stop),
            new Feature("biomes", BiomeUpscale::command, BiomeUpscale::modeName,
                    BiomeUpscale::clear, BiomeUpscale::stop),
            new Feature("noise", TerrainNoise::command, TerrainNoise::modeName,
                    TerrainNoise::clear, TerrainNoise::stop),
            new Feature("palettes", SavePalettes::command, SavePalettes::modeName,
                    SavePalettes::clear, SavePalettes::stop),
            new Feature("blend", StructureBlend::command, StructureBlend::modeName,
                    StructureBlend::clear, StructureBlend::stop),
            new Feature("ranges", ChunkRanges::command, ChunkRanges::modeName,
                    ChunkRanges::clear, ChunkRanges::stop),
            new Feature("paths", FeatureTrial.PATHS::command, FeatureTrial.PATHS::modeName,
                    FeatureTrial.PATHS::clear, FeatureTrial.PATHS::stop),
            new Feature("uniform", UniformPacking::command, UniformPacking::modeName,
                    UniformPacking::clear, UniformPacking::stop),
            new Feature("pacing", SavePacing::command, SavePacing::modeName,
                    SavePacing::clear, SavePacing::stop),
            new Feature("goals", FeatureTrial.GOALS::command, FeatureTrial.GOALS::modeName,
                    FeatureTrial.GOALS::clear, FeatureTrial.GOALS::stop),
            new Feature("contacts", FeatureTrial.CONTACTS::command, FeatureTrial.CONTACTS::modeName,
                    FeatureTrial.CONTACTS::clear, FeatureTrial.CONTACTS::stop),
            new Feature("collisions", FeatureTrial.COLLISIONS::command, FeatureTrial.COLLISIONS::modeName,
                    FeatureTrial.COLLISIONS::clear, FeatureTrial.COLLISIONS::stop),
            new Feature("items", FeatureTrial.ITEMS::command, FeatureTrial.ITEMS::modeName,
                    FeatureTrial.ITEMS::clear, FeatureTrial.ITEMS::stop),
            new Feature("candidates", FeatureTrial.CANDIDATES::command, FeatureTrial.CANDIDATES::modeName,
                    FeatureTrial.CANDIDATES::clear, FeatureTrial.CANDIDATES::stop),
            new Feature("slots", FeatureTrial.SLOTS::command, FeatureTrial.SLOTS::modeName,
                    FeatureTrial.SLOTS::clear, FeatureTrial.SLOTS::stop),
            new Feature("walk", FeatureTrial.WALK::command, FeatureTrial.WALK::modeName,
                    FeatureTrial.WALK::clear, FeatureTrial.WALK::stop));

    private static String status() {
        var message = new StringBuilder(MONITOR.status());
        for (var feature : FEATURES) {
            message.append(" | ").append(feature.name).append('=').append(feature.mode.get());
        }
        return message.toString();
    }

    @Override
    public void onInitializeServer() {
        ChunkObserver.register();
        ServerLifecycleEvents.SERVER_STARTING.register(server -> resetServer());
        ServerLifecycleEvents.SERVER_STOPPED.register(server -> resetServer());
        ServerTickEvents.START_SERVER_TICK.register(server -> {
            long now = System.nanoTime();
            MONITOR.begin(now);
            TraceProfile.begin(server.getTickCount(), now);
            SavePacing.begin(now, server.tickRateManager().nanosecondsPerTick());
            if (ChunkProfile.TIMINGS.isActive()) ChunkProfile.TICKS.begin(now);
        });
        ServerTickEvents.END_SERVER_TICK.register(server -> {
            long now = System.nanoTime();
            TraceProfile.end(now);
            SavePacing.end(now);
            MONITOR.end(now, server.tickRateManager().nanosecondsPerTick());
            if (ChunkProfile.TIMINGS.isActive()) ChunkProfile.TICKS.end(now);
            ChunkProfile.TIMINGS.tick();
            EntityProfile.tick();
        });

        CommandRegistrationCallback.EVENT.register((dispatcher, context, selection) -> {
            var root = Commands.literal("dust")
                    .requires(Commands.hasPermission(new PermissionCheck.Require(Permissions.COMMANDS_ADMIN)))
                    .then(report("status", DustServer::status))
                    .then(report("stats", MONITOR::stats))
                    .then(report("chunks", MONITOR::chunksWithStorage))
                    .then(report("reset", DustServer::reset))
                    .then(ChunkProfile.command())
                    .then(TraceProfile.command())
                    .then(EntityProfile.command());
            for (var feature : FEATURES) root.then(feature.command.get());
            dispatcher.register(root);
        });
    }

    private static LiteralArgumentBuilder<CommandSourceStack> report(String name, Supplier<String> action) {
        return Commands.literal(name).executes(ctx -> {
            String message = action.get();
            ctx.getSource().sendSuccess(() -> Component.literal(message), false);
            return 1;
        });
    }

    private static void resetServer() {
        for (var feature : FEATURES) feature.stop.run();
        reset();
    }

    private static String reset() {
        for (var feature : FEATURES) feature.clear.run();
        ChunkProfile.clear();
        TraceProfile.clear();
        EntityProfile.clear();
        return MONITOR.reset();
    }
}
