package com.oz_coden.dust.fabric;

import com.oz_coden.dust.server.ServerPolicy;
import com.mojang.brigadier.builder.LiteralArgumentBuilder;
import com.oz_coden.dust.monitor.ServerMonitor;
import java.util.List;
import java.util.function.Supplier;
import net.fabricmc.api.DedicatedServerModInitializer;
import net.fabricmc.fabric.api.command.v2.CommandRegistrationCallback;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLevelEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.network.chat.Component;
import net.minecraft.server.permissions.PermissionCheck;
import net.minecraft.server.permissions.Permissions;

/** Dedicated-server entry point. All experiments default to off. */
public final class DustServer implements DedicatedServerModInitializer {
    private static final ServerMonitor MONITOR = ChunkObserver.MONITOR;

    private record Feature(String name, Supplier<LiteralArgumentBuilder<CommandSourceStack>> command,
                           Supplier<String> mode, Runnable clear, Runnable enable, Runnable stop) {}

    private static final List<Feature> FEATURES = List.of(
            new Feature("selection", ChunkSelection::command, ChunkSelection::modeName,
                    ChunkSelection::clear, ChunkSelection::enable, ChunkSelection::stop),
            new Feature("loads", ChunkLoads::command, ChunkLoads::modeName,
                    ChunkLoads::clear, ChunkLoads::enable, ChunkLoads::stop),
            new Feature("biomes", BiomeUpscale::command, BiomeUpscale::modeName,
                    BiomeUpscale::clear, BiomeUpscale::enable, BiomeUpscale::stop),
            new Feature("noise", TerrainNoise::command, TerrainNoise::modeName,
                    TerrainNoise::clear, TerrainNoise::enable, TerrainNoise::stop),
            new Feature("palettes", SavePalettes::command, SavePalettes::modeName,
                    SavePalettes::clear, SavePalettes::enable, SavePalettes::stop),
            new Feature("blend", StructureBlend::command, StructureBlend::modeName,
                    StructureBlend::clear, StructureBlend::enable, StructureBlend::stop),
            new Feature("ranges", ChunkRanges::command, ChunkRanges::modeName,
                    ChunkRanges::clear, ChunkRanges::enable, ChunkRanges::stop),
            new Feature("paths", FeatureTrial.PATHS::command, FeatureTrial.PATHS::modeName,
                    FeatureTrial.PATHS::clear, FeatureTrial.PATHS::enable, FeatureTrial.PATHS::stop),
            new Feature("uniform", UniformPacking::command, UniformPacking::modeName,
                    UniformPacking::clear, UniformPacking::enable, UniformPacking::stop),
            new Feature("pacing", SavePacing::command, SavePacing::modeName,
                    SavePacing::clear, SavePacing::enable, SavePacing::stop),
            new Feature("goals", FeatureTrial.GOALS::command, FeatureTrial.GOALS::modeName,
                    FeatureTrial.GOALS::clear, FeatureTrial.GOALS::enable, FeatureTrial.GOALS::stop),
            new Feature("contacts", FeatureTrial.CONTACTS::command, FeatureTrial.CONTACTS::modeName,
                    FeatureTrial.CONTACTS::clear, FeatureTrial.CONTACTS::enable, FeatureTrial.CONTACTS::stop),
            new Feature("collisions", FeatureTrial.COLLISIONS::command, FeatureTrial.COLLISIONS::modeName,
                    FeatureTrial.COLLISIONS::clear, FeatureTrial.COLLISIONS::enable, FeatureTrial.COLLISIONS::stop),
            new Feature("items", FeatureTrial.ITEMS::command, FeatureTrial.ITEMS::modeName,
                    FeatureTrial.ITEMS::clear, FeatureTrial.ITEMS::enable, FeatureTrial.ITEMS::stop),
            new Feature("candidates", FeatureTrial.CANDIDATES::command, FeatureTrial.CANDIDATES::modeName,
                    FeatureTrial.CANDIDATES::clear, FeatureTrial.CANDIDATES::enable, FeatureTrial.CANDIDATES::stop),
            new Feature("slots", FeatureTrial.SLOTS::command, FeatureTrial.SLOTS::modeName,
                    FeatureTrial.SLOTS::clear, FeatureTrial.SLOTS::enable, FeatureTrial.SLOTS::stop),
            new Feature("walk", FeatureTrial.WALK::command, FeatureTrial.WALK::modeName,
                    FeatureTrial.WALK::clear, FeatureTrial.WALK::enable, FeatureTrial.WALK::stop));

    private static String status() {
        var message = new StringBuilder(MONITOR.status());
        for (var feature : FEATURES) {
            message.append(" | ").append(feature.name).append('=').append(HookSwitches.available(feature.name)
                    ? feature.mode.get() : "unavailable");
        }
        return message.toString();
    }

    @Override
    public void onInitializeServer() {
        var names = featureNames();
        if (names.size() != ServerPolicy.FEATURES.size() || !names.containsAll(ServerPolicy.FEATURES)) {
            throw new IllegalStateException("Feature handlers do not match the server policy");
        }
        PeerChannel.advertiseServer();
        TerrainSender.register();
        ChunkObserver.register();
        ServerLifecycleEvents.SERVER_STARTING.register(server -> {
            resetServer();
            ServerOptions.load();
        });
        ServerLevelEvents.UNLOAD.register((server, level) -> { RevisitCache.unload(level); LeafBudget.unload(level); MachineSleep.unload(level); });
        ServerLifecycleEvents.END_DATA_PACK_RELOAD.register((server, resources, success) -> WaterFlow.reset());
        ServerLifecycleEvents.SERVER_STOPPED.register(server -> resetServer());
        ServerTickEvents.START_SERVER_TICK.register(server -> {
            long now = System.nanoTime();
            MONITOR.begin(now);
            LeafBudget.begin();
            MachineSleep.begin();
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
                    .then(Commands.literal("config").executes(ctx -> report(ctx.getSource(), ServerOptions.describe()))
                            .then(Commands.literal("reload").executes(ctx -> {
                                if (ServerOptions.load()) return report(ctx.getSource(), ServerOptions.describe());
                                ctx.getSource().sendFailure(Component.literal("Dust | invalid configuration, see server log"));
                                return 0;
                            })))
                    .then(report("stats", MONITOR::stats))
                    .then(report("chunks", MONITOR::chunksWithStorage))
                    .then(report("reset", DustServer::reset))
                    .then(ChunkProfile.command())
                    .then(TraceProfile.command())
                    .then(EntityProfile.command());
            for (var feature : FEATURES) {
                var command = feature.command.get();
                if (HookSwitches.available(feature.name)) root.then(command);
                else {
                    var unavailable = Commands.literal(feature.name).executes(ctx -> unavailable(ctx.getSource(), feature.name));
                    for (var mode : command.getArguments()) {
                        unavailable.then(Commands.literal(mode.getName()).executes(ctx -> unavailable(ctx.getSource(), feature.name)));
                    }
                    root.then(unavailable);
                }
            }
            dispatcher.register(root);
        });
    }

    private static int unavailable(CommandSourceStack source, String feature) {
        source.sendFailure(Component.literal("Dust | " + feature + " unavailable | check dust-hooks.yml and restart"));
        return 0;
    }

    private static LiteralArgumentBuilder<CommandSourceStack> report(String name, Supplier<String> action) {
        return Commands.literal(name).executes(ctx -> {
            String message = action.get();
            ctx.getSource().sendSuccess(() -> Component.literal(message), false);
            return 1;
        });
    }

    private static int report(CommandSourceStack source, String message) {
        source.sendSuccess(() -> Component.literal(message), false);
        return 1;
    }

    static List<String> featureNames() {
        return FEATURES.stream().map(Feature::name).toList();
    }

    static void configure(ServerPolicy options) {
        for (var feature : FEATURES) {
            if (options.enabled().contains(feature.name) && HookSwitches.available(feature.name)) feature.enable.run();
            else feature.stop.run();
        }
    }

    private static void resetServer() {
        ServerOptions.reset();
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
