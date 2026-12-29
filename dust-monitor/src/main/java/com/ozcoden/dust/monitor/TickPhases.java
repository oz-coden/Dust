package com.ozcoden.dust.monitor;

/**
 * Server-thread-only capture. A complete cycle joins a tick to the gap immediately
 * following it. CPU counters are per-thread, collection counters are JVM-wide.
 */
public final class TickPhases {
    public record Span(int tick, long nanos, long cpuNanos, long gcMillis) {}
    public record Cycle(Span work, Span gap) {
        public long nanos() { return work.nanos() + gap.nanos(); }
    }

    private boolean inside;
    private long time;
    private long cpu;
    private long collections;
    private int ticks;
    private int cycles;
    private Span previous;
    private Span longestWork;
    private Span longestGap;
    private Cycle longestCycle;

    public void clear() {
        inside = false;
        ticks = cycles = 0;
        previous = longestWork = longestGap = null;
        longestCycle = null;
    }

    public void begin(long now, long cpuNanos, long gcMillis) {
        if (previous != null && now - time >= 0) {
            var gap = span(now, cpuNanos, gcMillis);
            long total = previous.nanos() + gap.nanos();
            if (total >= 0) {
                cycles++;
                if (longestGap == null || gap.nanos() > longestGap.nanos()) longestGap = gap;
                if (longestCycle == null || total > longestCycle.nanos()) longestCycle = new Cycle(previous, gap);
            }
        }
        previous = null;
        inside = true;
        remember(now, cpuNanos, gcMillis);
    }

    public void end(long now, long cpuNanos, long gcMillis) {
        if (inside && now - time >= 0) {
            ticks++;
            previous = span(now, cpuNanos, gcMillis);
            if (longestWork == null || previous.nanos() > longestWork.nanos()) longestWork = previous;
        } else {
            previous = null;
        }
        inside = false;
        remember(now, cpuNanos, gcMillis);
    }

    private void remember(long now, long cpuNanos, long gcMillis) {
        time = now;
        cpu = cpuNanos;
        collections = gcMillis;
    }

    private Span span(long now, long cpuNanos, long gcMillis) {
        return new Span(ticks, now - time, delta(cpuNanos, cpu), delta(gcMillis, collections));
    }

    private static long delta(long after, long before) {
        return before < 0 || after < before ? -1 : after - before;
    }

    public int ticks() { return ticks; }
    public int cycles() { return cycles; }
    public Span longestWork() { return longestWork; }
    public Span longestGap() { return longestGap; }
    public Cycle longestCycle() { return longestCycle; }
}
