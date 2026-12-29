package com.oz_coden.dust.optimization;

import com.oz_coden.dust.core.TickBudget;

/** Single-threaded optional work after the mandatory phase, in nanoseconds. */
public final class AdaptiveBudget {
    private final TickBudget tick;
    private final long recoveryStep;
    private long ceiling;
    private long margin;

    public AdaptiveBudget(TickBudget tick, long recoveryStep) {
        if (recoveryStep < 1) throw new IllegalArgumentException("Positive step required");
        this.tick = tick;
        this.recoveryStep = recoveryStep;
    }

    /** Call once per tick. A sudden spike removes headroom immediately. */
    public long begin(long mandatory, boolean backlogged) {
        long available = tick.available(mandatory, mandatory, 0);
        margin = tick.reserve();
        if (backlogged && available > 0) {
            long loan = (margin / 4) * 3;
            available += loan;
            margin -= loan;
        }
        ceiling = Math.min(available, ceiling + Math.min(Long.MAX_VALUE - ceiling, recoveryStep));
        return ceiling;
    }

    /** Include dispatch overhead and any overshoot in actual optional time. */
    public void finish(long spent) {
        if (spent < 0) throw new IllegalArgumentException("Negative duration");
        long overshoot = spent - ceiling;
        if (overshoot > margin) ceiling = Math.max(0, ceiling - overshoot);
    }
}
