package com.oz_coden.dust.fabric;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.oz_coden.dust.optimization.CandidateFilter;
import com.oz_coden.dust.server.ServerFeature.Mode;
import it.unimi.dsi.fastutil.longs.LongOpenHashSet;
import it.unimi.dsi.fastutil.longs.LongSet;
import it.unimi.dsi.fastutil.longs.LongSpliterator;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.stream.Collector;
import net.minecraft.server.level.ChunkMap;
import net.minecraft.world.level.chunk.LevelChunk;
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

    private static long limitedBatches;
    private static long smallBatches;

    static long limitedBatches() { return limitedBatches; }

    // Bound only the selection count. The sender still owns its fractional credit,
    // acknowledgements, nearest-first ordering and removal of successfully selected keys.
    public static boolean exceedsLimit(boolean memory, int pending) {
        if (mode != Mode.ON || memory) return false;
        int limit = ServerOptions.get().network().sendLimit();
        return limit > 0 && pending > limit;
    }

    public static int quota(int requested, boolean memory, int pending) {
        if (!exceedsLimit(memory, pending)) return requested;
        int limit = ServerOptions.get().network().sendLimit();
        if (requested <= limit) return requested;
        limitedBatches++;
        return limit;
    }

    static long smallBatches() { return smallBatches; }

    /** Only the vanilla all-fit branch. Null delegates the entire operation to the sender. */
    public static List<LevelChunk> small(LongSet pending, float quota, ChunkMap map, ChunkPos center) {
        if (mode != Mode.ON || pending.getClass() != LongOpenHashSet.class) return null;
        int size = pending.size();
        if (size < 1 || size > 8 || !(size <= quota)) return null;
        smallBatches++;
        if (size == 1) {
            var chunk = map.getChunkToSend(pending.iterator().nextLong());
            if (chunk == null) return List.of();
            pending.remove(chunk.getPos().pack());
            return List.of(chunk);
        }
        // The iterator and spliterator can visit ties in different orders.
        var ready = new ArrayList<LevelChunk>(size);
        pending.spliterator().forEachRemaining((long key) -> {
            var chunk = map.getChunkToSend(key);
            if (chunk != null) ready.add(chunk);
        });
        if (ready.size() > 1) ready.sort(Comparator.comparingInt(c -> center.distanceSquared(c.getPos())));
        for (var chunk : ready) pending.remove(chunk.getPos().pack());
        return List.copyOf(ready);
    }

    static void clear() {
        limitedBatches = smallBatches = 0;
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
