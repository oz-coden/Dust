package com.oz_coden.dust.fabric;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.oz_coden.dust.optimization.EmptyChunkDispatch;
import com.oz_coden.dust.server.ServerFeature.Mode;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.Executor;
import net.minecraft.world.level.ChunkPos;

/** A load captures one mode for both stages. No position survives the scheduling call here. */
public final class ChunkLoads {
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

    static void start(Mode mode) { current = new Session(mode); }
    static void clear() { start(current.mode); }
    static String modeName() { return current.mode.label(); }

    static String counters() {
        var session = current;
        return "upgrade " + report(session.upgrade) + " | parse " + report(session.parse);
    }

    private static String report(EmptyChunkDispatch stage) {
        return "empty=" + stage.empty() + " inline=" + stage.inlined() + " forwarded=" + stage.forwarded();
    }
}
