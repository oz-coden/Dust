package com.oz_coden.dust.forge;

import com.mojang.brigadier.builder.LiteralArgumentBuilder;
import com.oz_coden.dust.monitor.ServerMonitor;
import java.util.function.Supplier;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.network.chat.Component;
import net.minecraft.server.permissions.PermissionCheck;
import net.minecraft.server.permissions.Permissions;
import net.minecraftforge.event.RegisterCommandsEvent;
import net.minecraftforge.event.TickEvent.ServerTickEvent;
import net.minecraftforge.event.level.ChunkEvent;
import net.minecraftforge.event.server.ServerStartingEvent;
import net.minecraftforge.event.server.ServerStoppedEvent;
import net.minecraftforge.fml.IExtensionPoint.DisplayTest;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fml.javafmlmod.FMLJavaModLoadingContext;
import net.minecraftforge.fml.loading.FMLEnvironment;

@Mod("oz_coden_dust")
public final class DustForge {
    private final ServerMonitor monitor = new ServerMonitor();

    public DustForge(FMLJavaModLoadingContext context) {
        context.registerDisplayTest(DisplayTest.IGNORE_SERVER_VERSION);
        if (!FMLEnvironment.dist.isDedicatedServer()) return;
        ServerStartingEvent.BUS.addListener(event -> monitor.reset());
        ServerStoppedEvent.BUS.addListener(event -> monitor.reset());
        ServerTickEvent.Pre.BUS.addListener(event -> monitor.begin(System.nanoTime()));
        ServerTickEvent.Post.BUS.addListener(event ->
                monitor.end(System.nanoTime(), event.server().tickRateManager().nanosecondsPerTick()));
        ChunkEvent.Load.BUS.addListener(event -> monitor.activity().loaded(event.isNewChunk()));
        ChunkEvent.Unload.BUS.addListener(event -> monitor.activity().unloaded());
        RegisterCommandsEvent.BUS.addListener(event -> event.getDispatcher().register(Commands.literal("dust")
                .requires(Commands.hasPermission(new PermissionCheck.Require(Permissions.COMMANDS_ADMIN)))
                .then(report("status", () -> monitor.status() + " | Forge | monitoring only"))
                .then(report("stats", monitor::stats))
                .then(report("chunks", monitor::chunks))
                .then(report("reset", monitor::reset))));
    }

    private static LiteralArgumentBuilder<CommandSourceStack> report(String name, Supplier<String> action) {
        return Commands.literal(name).executes(ctx -> {
            String message = action.get();
            ctx.getSource().sendSuccess(() -> Component.literal(message), false);
            return 1;
        });
    }
}
