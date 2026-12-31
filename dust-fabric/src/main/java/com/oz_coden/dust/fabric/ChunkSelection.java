package com.oz_coden.dust.fabric;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.oz_coden.dust.optimization.CandidateFilter;
import com.oz_coden.dust.server.ServerFeature.Mode;
import it.unimi.dsi.fastutil.longs.LongOpenHashSet;
import it.unimi.dsi.fastutil.longs.LongSet;
import it.unimi.dsi.fastutil.longs.LongSpliterator;
import java.util.stream.Collector;
import java.util.stream.Stream;
import java.util.stream.StreamSupport;
import net.minecraft.world.level.ChunkPos;

/** Server-thread controls for the optional send selection experiment. */
public final class ChunkSelection {
    private static Mode mode = Mode.OFF;
    private static long checked;
    private static long mismatches;
    private static long applied;
    private static boolean failed;

    private ChunkSelection() {}

    public static Object collect(LongSet pending, int quota, ChunkPos center, Stream<Long> source,
                                 Collector<Long, ?, ?> least, Operation<Object> original) {
        if (mode == Mode.OFF || pending.getClass() != LongOpenHashSet.class || source.isParallel()
                || !CandidateFilter.eligible(pending.size(), quota)) {
            return original.call(source, least);
        }
        if (mode == Mode.VERIFY) {
            Object baseline = original.call(source, least);
            checked++;
            try {
                Object candidate = CandidateFilter.collect(pending.spliterator(), quota, center::distanceSquared, least);
                if (baseline.equals(candidate)) return baseline;
            } catch (RuntimeException error) {
                // The game has already produced its result. Stop the experiment if the probe failed.
                System.getLogger("Dust").log(System.Logger.Level.WARNING, "Selection check failed", error);
            }
            failed = true;
            mismatches++;
            mode = Mode.OFF;
            return baseline;
        }
        // Only consume a direct primitive source. Preserve any intervening stream stages.
        var input = source.spliterator();
        if (!(input instanceof LongSpliterator keys) || input.getExactSizeIfKnown() != pending.size()) {
            return original.call(StreamSupport.stream(input, false), least);
        }
        Object result = CandidateFilter.collect(keys, quota, center::distanceSquared, least);
        applied++;
        return result;
    }

    static void clear() {
        failed = false;
        checked = mismatches = applied = 0;
    }

    // Selection accumulates samples across mode changes until /dust reset.
    static void start(Mode requested) {
        failed = false;
        mode = requested;
    }

    static String modeName() { return failed ? "failed" : mode.label(); }

    static String counters() {
        return "checked=" + checked + " mismatches=" + mismatches + " applied=" + applied;
    }
}
