package com.oz_coden.dust.optimization;

import java.util.Spliterator;
import java.util.function.BiConsumer;
import java.util.function.LongConsumer;
import java.util.function.LongToIntFunction;
import java.util.stream.Collector;

/**
 * Sequential input filter for the bounded least-k collector used by the 26.4.1 sender.
 * Its 2k buffer and rejection rule are part of this optimization's assumptions.
 */
public final class CandidateFilter<A> implements LongConsumer {
    private final int sampleSize;
    private final LongToIntFunction distance;
    private final A state;
    private final BiConsumer<A, Long> offer;
    private int limit = Integer.MAX_VALUE;
    private int target = Integer.MAX_VALUE;
    private int seen;
    private int nearest = Integer.MAX_VALUE;
    private int farthest;

    private CandidateFilter(int quota, LongToIntFunction distance, Collector<Long, A, ?> least) {
        this.sampleSize = 2 * quota;
        this.distance = distance;
        state = least.supplier().get();
        offer = least.accumulator();
    }

    public static boolean eligible(int size, int quota) {
        return quota >= 1 && quota <= 9 && size >= 128 && size >= 32 * quota;
    }

    public static <A, R> R collect(Spliterator.OfLong input, int quota, LongToIntFunction distance,
                                   Collector<Long, A, R> least) {
        var filter = new CandidateFilter<>(quota, distance, least);
        input.forEachRemaining(filter);
        return least.finisher().apply(filter.state);
    }

    @Override
    public void accept(long key) {
        int d = distance.applyAsInt(key);
        if (d > limit) return;
        offer.accept(state, key);
        // Overflowed distances still participate in the original signed comparison.
        if (d < 0 || d > target) return;

        // After 2k offers within a radius, the last trim retained k points within it
        // (or the collector already had a tighter threshold). Fewer than k offers
        // can be waiting for the next trim. Keep all boundary ties in encounter order.
        nearest = Math.min(nearest, d);
        farthest = Math.max(farthest, d);
        if (++seen == sampleSize) {
            limit = farthest;
            // Try a smaller radius for the next sample. Only the proven limit can reject a key.
            target = nearest + (farthest - nearest) / 2;
            seen = 0;
            nearest = Integer.MAX_VALUE;
            farthest = 0;
        }
    }
}
