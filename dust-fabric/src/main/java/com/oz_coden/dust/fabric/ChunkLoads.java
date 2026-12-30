package com.oz_coden.dust.fabric;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.mojang.brigadier.builder.LiteralArgumentBuilder;
import com.oz_coden.dust.optimization.EmptyChunkDispatch;
import java.util.Locale;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.Executor;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.network.chat.Component;
import net.minecraft.world.level.ChunkPos;

/** A load captures one mode for both stages. No position survives the scheduling call here. */
public final class ChunkLoads {
    private enum Mode { OFF, OBSERVE, ON }

    private record Session(Mode mode, EmptyChunkDispatch upgrade, EmptyChunkDispatch parse) {
        Session(Mode mode) {
            this(mode, new EmptyChunkDispatch(mode == Mode.ON), new EmptyChunkDispatch(mode == Mode.ON));
        }
    }

    private record Request(ChunkPos pos, Session session) {}

    private static final ScopedValue<Request> LOAD = ScopedValue.newInstance();
    private static volatile Session current = new Session(Mode.OFF);

    private ChunkLoads() {}

    public static <T> T schedule(ChunkPos pos, Operation<T> original) {
        Session session = current;
        if (session.mode == Mode.OFF) return original.call(pos);
        return ScopedValue.where(LOAD, new Request(pos, session)).call(() -> original.call(pos));
    }

    public static Executor route(ChunkPos pos, boolean parse, CompletableFuture<?> source, Executor background) {
        if (!LOAD.isBound()) return background;
        Request request = LOAD.get();
        // The save path also calls readChunk to check for an existing full chunk.
        if (request.pos != pos) return background;
        var stage = parse ? request.session.parse : request.session.upgrade;
        return stage.route(source, background);
    }

    static void clear() {
        current = new Session(current.mode);
    }

    static void enable() { current = new Session(Mode.ON); }

    static void stop() {
        current = new Session(Mode.OFF);
    }

    static String modeName() {
        return current.mode.name().toLowerCase(Locale.ROOT);
    }

    static LiteralArgumentBuilder<CommandSourceStack> command() {
        var command = Commands.literal("loads").executes(ctx -> show(ctx.getSource()));
        for (Mode mode : Mode.values()) {
            command.then(Commands.literal(mode.name().toLowerCase(Locale.ROOT)).executes(ctx -> {
                current = new Session(mode);
                return show(ctx.getSource());
            }));
        }
        return command;
    }

    private static int show(CommandSourceStack source) {
        Session session = current;
        source.sendSuccess(() -> Component.literal("Dust | loads " + modeName()
                + " | upgrade " + report(session.upgrade) + " | parse " + report(session.parse)), false);
        return 1;
    }

    private static String report(EmptyChunkDispatch stage) {
        return "empty=" + stage.empty() + " inline=" + stage.inlined() + " forwarded=" + stage.forwarded();
    }
}
