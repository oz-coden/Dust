package com.oz_coden.dust.monitor;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

/** Single-threaded, bounded trace. All elapsed times are exclusive, in nanoseconds. */
public final class TickTrace {
    public static final int LIMIT = 1200;
    public enum Stage {
        OTHER, LEVEL, ENTITIES, CHUNKS, DISTANCE, SIMULATION, BROADCAST, TRACKING,
        UNLOAD, EAGER_SAVE, SEND, CONNECTION, AUTOSAVE
    }

    public static final class Sample {
        private final int serverTick;
        private final long nanos;
        private final long cpuNanos;
        private final long[] times;
        private final int saveQueue;
        private final int sendQueue;

        private Sample(TickTrace trace, long elapsed, long cpu) {
            serverTick = trace.serverTick;
            nanos = elapsed;
            cpuNanos = cpu;
            times = trace.times.clone();
            saveQueue = trace.saveQueue;
            sendQueue = trace.sendQueue;
        }

        public int serverTick() { return serverTick; }
        public long nanos() { return nanos; }
        public long cpuNanos() { return cpuNanos; }
        public long nanos(Stage stage) { return times[stage.ordinal()]; }
        public int saveQueue() { return saveQueue; }
        public int sendQueue() { return sendQueue; }
    }

    private final List<Sample> samples = new ArrayList<>();
    private final long[] times = new long[Stage.values().length];
    private final Stage[] stack = new Stage[32];
    private int depth;
    private int serverTick;
    private long start;
    private long last;
    private long cpuStart;
    private int saveQueue;
    private int sendQueue;
    private int dropped;
    private int slowest;
    private boolean active;
    private boolean inside;
    private boolean invalid;

    public boolean start() {
        if (active) return false;
        clear();
        active = true;
        return true;
    }

    public void clear() {
        stop();
        samples.clear();
        dropped = 0;
        slowest = 0;
    }

    public void stop() {
        active = inside = false;
    }

    public boolean active() { return active; }
    public boolean recording() { return inside && !invalid; }
    public int dropped() { return dropped; }
    public int size() { return samples.size(); }
    public int slowestIndex() { return slowest; }
    public Sample sample(int index) { return samples.get(index); }
    public List<Sample> snapshot() { return List.copyOf(samples); }

    public void begin(int tick, long now, long cpu) {
        if (!active) return;
        if (inside) {
            dropped++;
            checkLimit();
            if (!active) return;
        }
        inside = true;
        invalid = false;
        depth = 0;
        stack[0] = Stage.OTHER;
        Arrays.fill(times, 0);
        saveQueue = sendQueue = -1;
        start = last = now;
        cpuStart = cpu;
        serverTick = tick;
    }

    // A child pauses its parent. Any unbalanced hooks invalidate this tick only.
    private void charge(long now) {
        long delta = now - last;
        if (delta < 0 || now - start < 0) invalid = true;
        else times[stack[depth].ordinal()] += delta;
        last = now;
    }

    public void enter(Stage stage, long now) {
        if (!recording()) return;
        if (depth + 1 == stack.length || stage == null || stage == Stage.OTHER) {
            invalid = true;
            return;
        }
        charge(now);
        stack[++depth] = stage;
    }

    public void leave(Stage stage, long now) {
        if (!recording()) return;
        if (depth == 0 || stack[depth] != stage) {
            invalid = true;
            return;
        }
        charge(now);
        depth--;
    }

    public void observeSaveQueue(int count) {
        if (recording()) saveQueue = Math.max(saveQueue, count);
    }
    public void observeSendQueue(int count) {
        if (recording()) sendQueue = Math.max(sendQueue, count);
    }

    public void end(long now, long cpu) {
        if (!inside) return;
        inside = false;
        charge(now);
        if (invalid || depth != 0) {
            dropped++;
        } else {
            long elapsed = now - start;
            long used = cpuStart < 0 || cpu < cpuStart ? -1 : cpu - cpuStart;
            if (samples.isEmpty() || elapsed > samples.get(slowest).nanos()) slowest = samples.size();
            samples.add(new Sample(this, elapsed, used));
        }
        checkLimit();
    }

    private void checkLimit() {
        if (samples.size() + dropped >= LIMIT) stop();
    }
}
