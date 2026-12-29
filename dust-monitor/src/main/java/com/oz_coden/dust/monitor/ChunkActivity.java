package com.oz_coden.dust.monitor;

/**
 * Totals across dimensions since reset. Region callbacks can arrive from I/O workers.
 * Hold the monitor only for counters, never for game calls, formatting or disk access.
 */
public final class ChunkActivity {
    public record Stats(long generated, long existing, long unloaded,
                        long reads, long emptyReads, long writes, long recordBytes,
                        long saves, long flushes, long lastSaveNanos, long maxSaveNanos) {}

    private long generated, existing, unloaded;
    private long reads, emptyReads, writes, recordBytes;
    private long saves, flushes, lastSaveNanos, maxSaveNanos;
    private long saveStart;
    private boolean saving;

    public synchronized void loaded(boolean newlyGenerated) {
        if (newlyGenerated) generated++;
        else existing++;
    }

    public synchronized void unloaded() {
        unloaded++;
    }

    public synchronized void read(boolean found) {
        if (found) reads++;
        else emptyReads++;
    }

    public synchronized void written(int bytes) {
        writes++;
        recordBytes += bytes;
    }

    public synchronized void beginSave(long now) {
        saveStart = now;
        saving = true;
    }

    public synchronized void endSave(long now, boolean flush) {
        if (!saving) return;
        saving = false;
        long elapsed = now - saveStart;
        if (elapsed < 0) return;
        saves++;
        if (flush) flushes++;
        lastSaveNanos = elapsed;
        maxSaveNanos = Math.max(maxSaveNanos, elapsed);
    }

    public synchronized Stats snapshot() {
        return new Stats(generated, existing, unloaded, reads, emptyReads, writes, recordBytes,
                saves, flushes, lastSaveNanos, maxSaveNanos);
    }

    public synchronized void clear() {
        generated = existing = unloaded = 0;
        reads = emptyReads = writes = recordBytes = 0;
        saves = flushes = lastSaveNanos = maxSaveNanos = 0;
        saving = false;
    }
}
