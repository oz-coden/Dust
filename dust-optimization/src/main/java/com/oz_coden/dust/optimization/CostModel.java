package com.oz_coden.dust.optimization;

import com.oz_coden.dust.core.Work.Kind;

/** Fixed-size history. One sample updates one class, never a player or chunk key. */
public final class CostModel {
    static final int HISTORY_TICKS = 40;

    private final long[] means = new long[Kind.values().length];
    private final long[] deviations = new long[means.length];
    private final int[] age = new int[means.length];

    // Forget stale estimates so a one-off stall cannot suppress a class forever.
    public void advanceTick() {
        for (int i = 0; i < age.length; i++) {
            if (means[i] != 0 && ++age[i] >= HISTORY_TICKS) {
                means[i] = deviations[i] = 0;
            }
        }
    }

    public long estimate(Kind kind, long initial) {
        if (initial < 1) throw new IllegalArgumentException("Positive seed required");
        int i = kind.ordinal();
        if (kind == Kind.FIXED || means[i] == 0) return initial;
        return means[i] + Math.min(Long.MAX_VALUE - means[i], deviations[i] / 2);
    }

    public void record(Kind kind, long elapsed) {
        if (elapsed < 0) throw new IllegalArgumentException("Negative duration");
        int i = kind.ordinal();
        if (kind == Kind.FIXED) return;
        age[i] = 0;
        long sample = Math.max(1, elapsed);
        if (means[i] == 0) {
            means[i] = sample;
            return;
        }
        long error = sample - means[i];
        means[i] += error / 2;
        deviations[i] += (Math.abs(error) - deviations[i]) / 4;
    }
}
