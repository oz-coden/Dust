package com.oz_coden.dust.core;

/** Nearest-rank percentiles for sorted tick, stage or frame durations. */
public final class Percentiles {
    private Percentiles() {}

    public static long rank(long[] sorted, int percent) {
        if (sorted.length == 0 || percent < 1 || percent > 100) throw new IllegalArgumentException();
        return sorted[(int) ((sorted.length * (long) percent - 1) / 100)];
    }
}
