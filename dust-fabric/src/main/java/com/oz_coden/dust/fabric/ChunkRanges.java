package com.oz_coden.dust.fabric;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.oz_coden.dust.optimization.RangeResults;
import com.oz_coden.dust.server.ServerFeature.Mode;
import java.util.List;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.atomic.LongAdder;

/** One counter set per command session. Never retains chunk lists or futures. */
public final class ChunkRanges {
    private static volatile ChunkRanges active;
    private final LongAdder small = new LongAdder();
    private final LongAdder large = new LongAdder();
    private final LongAdder fallback = new LongAdder();

    private ChunkRanges() {}

    public static <T> CompletableFuture<List<T>> collect(List<? extends CompletableFuture<T>> requests,
                                                         Operation<CompletableFuture<List<T>>> original) {
        var session = active;
        if (session != null) {
            var result = RangeResults.combine(requests);
            if (result != null) {
                (requests.size() == 9 ? session.small : session.large).increment();
                return result;
            }
            session.fallback.increment();
        }
        return original.call(requests);
    }

    static void start(Mode mode) { active = mode == Mode.ON ? new ChunkRanges() : null; }
    static void clear() { if (active != null) active = new ChunkRanges(); }
    static String modeName() { return active == null ? "off" : "on"; }

    static String counters() {
        var session = active;
        return session == null ? "grid3=0 grid5=0 fallback=0"
                : "grid3=" + session.small.sum() + " grid5=" + session.large.sum()
                        + " fallback=" + session.fallback.sum();
    }
}
