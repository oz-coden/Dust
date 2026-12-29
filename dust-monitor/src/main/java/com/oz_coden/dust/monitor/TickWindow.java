package com.oz_coden.dust.monitor;

import com.oz_coden.dust.core.TickBudget;
import java.util.Arrays;

/** Server-thread only. Hot path stores a duration and a comparison per tick. */
public final class TickWindow {
    public record Stats(int samples, int overPeriod, long p50, long p95, long p99,
                        long max, long period, long lastHeadroom) {}

    private final long[] durations;
    private final boolean[] overruns;
    private int next;
    private int count;
    private int late;
    private boolean started;
    private long start;
    private long period;

    public TickWindow(int capacity) {
        if (capacity < 1) throw new IllegalArgumentException("Empty window");
        durations = new long[capacity];
        overruns = new boolean[capacity];
    }

    public void begin(long now) {
        start = now;
        started = true;
    }

    public void end(long now, long periodNanos) {
        if (!started) return;
        started = false;
        long duration = now - start;
        if (duration < 0 || periodNanos <= 0) return;
        if (count == durations.length) {
            if (overruns[next]) late--;
        } else {
            count++;
        }
        period = periodNanos;
        durations[next] = duration;
        overruns[next] = duration > period;
        if (overruns[next]) late++;
        next = (next + 1) % durations.length;
    }

    public int size() {
        return count;
    }

    /** Discard the partial tick that contains the reset command, too. */
    public void clear() {
        count = next = late = 0;
        started = false;
    }

    /** Sort a bounded copy only on explicit request. Durations are nanoseconds. */
    public Stats snapshot() {
        if (count == 0) return new Stats(0, 0, 0, 0, 0, 0, 0, 0);
        long last = durations[next == 0 ? durations.length - 1 : next - 1];
        long[] sorted = Arrays.copyOf(durations, count);
        Arrays.sort(sorted);
        TickBudget budget = new TickBudget(period, period / 10);
        return new Stats(count, late, rank(sorted, 50), rank(sorted, 95), rank(sorted, 99),
                sorted[count - 1], period, budget.available(last, last, 0));
    }

    private static long rank(long[] sorted, int percentile) {
        return sorted[(int) ((sorted.length * (long) percentile - 1) / 100)];
    }
}
