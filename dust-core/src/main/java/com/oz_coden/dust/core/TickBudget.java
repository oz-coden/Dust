package com.oz_coden.dust.core;

/** All durations are nanoseconds. Actual elapsed time includes mandatory work. */
public record TickBudget(long period, long reserve) {
    public TickBudget {
        if (period <= 0 || reserve < 0 || reserve >= period) {
            throw new IllegalArgumentException("Invalid tick period or reserve");
        }
    }

    public long available(long predictedMandatory, long elapsed, long optionalSpent) {
        if (predictedMandatory < 0 || optionalSpent < 0 || elapsed < optionalSpent) {
            throw new IllegalArgumentException("Inconsistent timing");
        }
        long limit = period - reserve;
        return Math.max(0, Math.min(limit - elapsed,
                Math.max(0, limit - predictedMandatory) - optionalSpent));
    }
}
