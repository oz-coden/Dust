package com.oz_coden.dust.client;

import java.util.Arrays;

/** Frame intervals and the extraction work done at the start of each interval. */
public final class FrameSamples {
    private final long[] gaps = new long[16384];
    private final long[] costs = new long[gaps.length];
    private int count;

    public void record(long interval, long work) {
        if (interval <= 0 || work < 0 || count == gaps.length) {
            throw new IllegalStateException("Invalid or excessive frame samples");
        }
        gaps[count] = interval;
        costs[count++] = work;
    }

    public int size() { return count; }
    public void clear() { count = 0; }

    public long percentile(boolean extraction, int percent) {
        if (percent < 1 || percent > 100 || count == 0) throw new IllegalArgumentException();
        long[] sorted = Arrays.copyOf(extraction ? costs : gaps, count);
        Arrays.sort(sorted);
        return sorted[(count * percent - 1) / 100];
    }
}
