package com.oz_coden.dust.core;

/** Server-thread tick pressure for optional eager saves. Times are nanoseconds. */
public final class EagerSaveBudget {
    public static final int FULL = 20;
    private long start;
    private long lastElapsed;
    private long period;
    private boolean active;
    private int target = FULL;
    private int coolTicks;

    public void begin(long now, long periodNanos) {
        if (active || periodNanos != period) reset();
        start = now;
        lastElapsed = 0;
        period = periodNanos;
        active = periodNanos > 0;
    }

    /** A partial tick may tighten the target but cannot advance recovery. */
    public int limit(long now) {
        if (!active) return FULL;
        long elapsed = now - start;
        if (elapsed < lastElapsed) {
            reset();
            return FULL;
        }
        lastElapsed = elapsed;
        if (elapsed >= period - period / 10) target = 5;
        else if (elapsed >= period - period / 4) target = Math.min(target, 10);
        return target;
    }

    public boolean end(long now) {
        limit(now);
        if (!active) return false;
        active = false;
        // Require four completed ticks below 60% per upward step.
        if (target == FULL || now - start >= threeFifths(period)) {
            coolTicks = 0;
        } else if (++coolTicks == 4) {
            target *= 2;
            coolTicks = 0;
        }
        return true;
    }

    // Round up without multiplying a potentially large period by three first.
    private static long threeFifths(long value) {
        return value / 5 * 3 + (value % 5 * 3 + 4) / 5;
    }

    public int target() { return target; }

    private void reset() {
        active = false;
        target = FULL;
        coolTicks = 0;
    }
}
