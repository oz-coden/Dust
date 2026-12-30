package com.oz_coden.dust.monitor;

import com.oz_coden.dust.core.Percentiles;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.concurrent.CompletableFuture;
import java.util.function.LongSupplier;

/** Optional elapsed-time samples. Each session has a fresh identity, including after reset. */
public final class ChunkTimings {
    public enum Stage {
        INITIAL_LOAD, RESTORE, STRUCTURE_STARTS, STRUCTURE_REFERENCES, NOISE_BIOMES, BIOMES,
        TERRAIN, FEATURES, INITIALIZE_LIGHT, LIGHT, SPAWN, FULL, OTHER,
        REGION_READ, REGION_EMPTY, SAVE_COPY, SAVE_TAG, SAVE_REQUEST, REGION_WRITE,
        AUTOSAVE, SAVE_EVERYTHING, SAVE_PLAYERS, SAVE_PLAYER, PLAYER_DATA, PLAYER_STATS, PLAYER_ADVANCEMENTS, SAVE_WORLDS
    }

    public record Mark(Object session, long start) {}
    public record Row(Stage stage, long count, long total, long p95, long max) {}
    public record Report(boolean active, int ticks, int pending, long failed, long skipped, List<Row> rows) {}

    public static final int MAX_TICKS = 1200;
    public static final int WINDOW = 512;
    public static final int MAX_PENDING = 2048;

    private static final class Bucket {
        private final long[] recent = new long[WINDOW];
        private long count;
        private long total;
        private long max;

        void add(long nanos) {
            recent[(int) (count % WINDOW)] = nanos;
            count++;
            total += nanos;
            max = Math.max(max, nanos);
        }

        SampleCopy copy(Stage stage) {
            return new SampleCopy(stage, count, total, max, Arrays.copyOf(recent, (int) Math.min(count, WINDOW)));
        }
    }

    private record SampleCopy(Stage stage, long count, long total, long max, long[] samples) {
        Row summarize() {
            Arrays.sort(samples);
            return new Row(stage, count, total, Percentiles.rank(samples, 95), max);
        }
    }

    private final LongSupplier clock;
    private final Bucket[] buckets = new Bucket[Stage.values().length];
    private volatile Object active;
    private int ticks;
    private int pending;
    private int outstanding; // Includes prior sessions. Never reset while callbacks can still arrive.
    private long failed;
    private long skipped;

    public ChunkTimings(LongSupplier clock) {
        this.clock = clock;
    }

    public boolean isActive() {
        return active != null;
    }

    public synchronized boolean start() {
        if (active != null) return false;
        clear();
        Arrays.setAll(buckets, i -> new Bucket());
        active = new Object();
        return true;
    }

    public synchronized void clear() {
        active = null;
        Arrays.fill(buckets, null);
        ticks = pending = 0;
        failed = skipped = 0;
    }

    /** Freeze results, including the number still waiting when the session closed. */
    public synchronized void stop() {
        active = null;
    }

    public synchronized void tick() {
        if (active != null && ++ticks == MAX_TICKS) stop();
    }

    public Mark begin() {
        Object session = active;
        return session == null ? null : new Mark(session, clock.getAsLong());
    }

    public void finish(Mark mark, Stage stage) {
        if (mark != null) record(mark, stage, clock.getAsLong(), false, false);
    }

    /** Observe the original future. Never return a dependent stage to the game or wait for it. */
    public void follow(Mark mark, Stage stage, CompletableFuture<?> result) {
        if (mark == null || mark.session() != active) return;
        // Avoid invoking unknown completion semantics supplied by a third-party future.
        if (result == null || result.getClass() != CompletableFuture.class) {
            synchronized (this) {
                if (mark.session() == active) skipped++;
            }
            return;
        }
        if (result.isDone()) {
            record(mark, stage, clock.getAsLong(), result.isCompletedExceptionally(), false);
            return;
        }
        synchronized (this) {
            if (mark.session() != active) return;
            if (outstanding >= MAX_PENDING) {
                skipped++;
                return;
            }
            outstanding++;
            pending++;
        }
        // Completion can be inline. Hold no monitor while calling the future.
        result.whenComplete((ignored, error) -> record(mark, stage, clock.getAsLong(), error != null, true));
    }

    private synchronized void record(Mark mark, Stage stage, long end, boolean error, boolean deferred) {
        if (deferred) outstanding--;
        if (mark.session() != active) return;
        if (deferred) pending--;
        long elapsed = end - mark.start();
        if (error) failed++;
        else if (elapsed < 0) skipped++;
        else buckets[stage.ordinal()].add(elapsed);
    }

    public Report snapshot() {
        List<SampleCopy> copies = new ArrayList<>();
        boolean running;
        int age;
        int waiting;
        long errors;
        long dropped;
        synchronized (this) {
            running = active != null;
            age = ticks;
            waiting = pending;
            errors = failed;
            dropped = skipped;
            for (Stage stage : Stage.values()) {
                Bucket b = buckets[stage.ordinal()];
                if (b != null && b.count > 0) copies.add(b.copy(stage));
            }
        }
        // Sort only on operator request, outside the critical section shared with game workers.
        return new Report(running, age, waiting, errors, dropped, copies.stream().map(SampleCopy::summarize).toList());
    }
}
