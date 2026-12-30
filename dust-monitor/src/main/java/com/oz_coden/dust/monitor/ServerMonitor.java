package com.oz_coden.dust.monitor;

import java.util.Locale;

/** One instance per server. Only the chunk counters accept worker callbacks. */
public final class ServerMonitor {
    private static final int CAPACITY = 1200;
    private final TickWindow ticks = new TickWindow(CAPACITY);
    private final ChunkActivity chunks = new ChunkActivity();

    public ChunkActivity activity() { return chunks; }
    public void begin(long now) { ticks.begin(now); }
    public void end(long now, long period) { ticks.end(now, period); }

    public String reset() {
        ticks.clear();
        chunks.clear();
        return "Dust | samples cleared";
    }

    public String status() {
        return "Dust | samples=" + ticks.size() + "/" + CAPACITY;
    }

    public String stats() {
        var s = ticks.snapshot();
        if (s.samples() == 0) return "Dust | no completed ticks";
        return String.format(Locale.ROOT,
                "Dust | samples=%d | ms p50=%.2f p95=%.2f p99=%.2f max=%.2f"
                        + " | over-period=%d | last period=%.2f ms estimated slack=%.2f ms",
                s.samples(), s.p50() / 1e6, s.p95() / 1e6, s.p99() / 1e6, s.max() / 1e6,
                s.overPeriod(), s.period() / 1e6, s.lastHeadroom() / 1e6);
    }

    public String chunks() { return lifecycle(chunks.snapshot()); }

    private static String lifecycle(ChunkActivity.Stats s) {
        return "Dust | since reset | generated=" + s.generated() + " existing=" + s.existing()
                + " unloaded=" + s.unloaded();
    }

    /** Only adapters with region and server-save hooks can report these fields. */
    public String chunksWithStorage() {
        var s = chunks.snapshot();
        String totals = lifecycle(s) + " | region reads=" + s.reads() + " empty=" + s.emptyReads()
                + " writes=" + s.writes() + " recordBytes=" + s.recordBytes()
                + " | server saves=" + s.saves() + " flushes=" + s.flushes();
        if (s.saves() == 0) return totals;
        return totals + String.format(Locale.ROOT, " last=%.2f ms max=%.2f ms",
                s.lastSaveNanos() / 1e6, s.maxSaveNanos() / 1e6);
    }
}
