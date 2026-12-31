package com.oz_coden.dust.fabric;

import com.mojang.brigadier.builder.LiteralArgumentBuilder;
import com.oz_coden.dust.monitor.ServerMonitor;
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

    @Override
    public void onInitializeServer() {
        PeerChannel.advertiseServer();
        TerrainSender.register();
        ChunkObserver.register();
        ServerLifecycleEvents.SERVER_STARTING.register(server -> {
            resetServer();
            ServerOptions.load();
        });
        ServerLevelEvents.UNLOAD.register((server, level) -> {
            RevisitCache.unload(level);
            LeafBudget.unload(level);
            MachineSleep.unload(level);
        });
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
                    .then(report("status", () -> ServerFeatures.status(MONITOR.status())))
                    .then(report("hooks", () -> HookSwitches.plan().describe()))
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
            ServerFeatures.register(root);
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

    private static int report(CommandSourceStack source, String message) {
        source.sendSuccess(() -> Component.literal(message), false);
        return 1;
    }

    private static void resetServer() {
        ServerOptions.reset();
        reset();
    }

    private static String reset() {
        ServerFeatures.clear();
        ChunkProfile.clear();
        TraceProfile.clear();
        EntityProfile.clear();
        return MONITOR.reset();
    }
}
