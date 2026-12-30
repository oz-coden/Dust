package com.oz_coden.dust.server;

/** Pure scheduling decisions for optional server-side throttling. */
public final class ServerCadence {
    private ServerCadence() {}

    public static boolean due(long phase, int period) {
        return phase % period == 0;
    }

    /** True if an empty, enabled hopper can skip this poll. Decreasing the interval can wake it early. */
    public static boolean waiting(int remaining, int interval) {
        return remaining > 0 && remaining < interval;
    }
}
