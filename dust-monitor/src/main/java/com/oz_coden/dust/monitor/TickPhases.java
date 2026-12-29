package com.oz_coden.dust.monitor;

/**
 * Server-thread-only capture. A complete cycle joins a tick to the gap immediately
 * following it. CPU counters are per-thread, collection counters are JVM-wide.
 */
public final class TickPhases {
    public record Work(long batches, long holders, long holderNanos, long submits, long submitNanos) {}
    public record Span(int tick, long nanos, long cpuNanos, long gcMillis, Work chunks) {}
    public record Cycle(Span work, Span gap) {
        public long nanos() { return work.nanos() + gap.nanos(); }
    }

    // Re-entrant updates can nest. Count the work, but charge the elapsed time only once.
    private static final class Activity {
        private int depth;
        private long start;
        private long count;
        private long nanos;

        void begin(int amount, long now) {
            if (depth++ == 0) start = now;
            count += amount;
        }

        void end(long now) {
            if (depth > 0 && --depth == 0 && now - start >= 0) nanos += now - start;
        }

        void reset() {
            depth = 0;
            count = nanos = 0;
        }
    }

    private final Activity updates = new Activity();
    private final Activity submits = new Activity();
    private long batches;
    private long pastBatches;
    private long pastHolders;
    private long pastHolderTime;
    private long pastSubmits;
    private long pastSubmitTime;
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
        resetWork();
        pastBatches = pastHolders = pastHolderTime = pastSubmits = pastSubmitTime = 0;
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

    public void beginHolders(int count, long now) {
        batches++;
        updates.begin(count, now);
    }

    public void endHolders(long now) { updates.end(now); }
    public void beginSubmit(long now) { submits.begin(1, now); }
    public void endSubmit(long now) { submits.end(now); }

    /** Includes partial intervals at the start or end of an operator capture. */
    public Work totals() {
        return new Work(pastBatches + batches, pastHolders + updates.count, pastHolderTime + updates.nanos,
                pastSubmits + submits.count, pastSubmitTime + submits.nanos);
    }

    private void resetWork() {
        pastBatches += batches;
        pastHolders += updates.count;
        pastHolderTime += updates.nanos;
        pastSubmits += submits.count;
        pastSubmitTime += submits.nanos;
        updates.reset();
        submits.reset();
        batches = 0;
    }

    private void remember(long now, long cpuNanos, long gcMillis) {
        resetWork();
        time = now;
        cpu = cpuNanos;
        collections = gcMillis;
    }

    private Span span(long now, long cpuNanos, long gcMillis) {
        Work work = new Work(batches, updates.count, updates.nanos, submits.count, submits.nanos);
        return new Span(ticks, now - time, delta(cpuNanos, cpu), delta(gcMillis, collections), work);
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
