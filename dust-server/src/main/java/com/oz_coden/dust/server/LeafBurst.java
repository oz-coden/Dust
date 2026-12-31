package com.oz_coden.dust.server;

/** Per-level admission window. The ordinary tick queue owns every deferred entry. */
public final class LeafBurst {
    public static final int MAX_DELAY = 8;
    private long window = Long.MIN_VALUE;
    private long drainThrough = Long.MIN_VALUE;
    private int admitted;

    /** The next eight ticks can drain a burst without feeding it back into this policy. */
    public int delay(long time, int batchSize) {
        if (window != time) {
            if (time > window && time <= drainThrough) return 0;
            window = time;
            drainThrough = time;
            admitted = 0;
        }
        int delay = admitted++ / batchSize;
        if (delay == 0 || delay > MAX_DELAY || time > Long.MAX_VALUE - MAX_DELAY) return 0;
        drainThrough = time + MAX_DELAY;
        return delay;
    }
}
