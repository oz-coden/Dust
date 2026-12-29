package com.ozcoden.dust.fabric;

import com.ozcoden.dust.monitor.TickPhases;
import java.lang.management.GarbageCollectorMXBean;
import java.lang.management.ManagementFactory;
import java.lang.management.ThreadMXBean;
import java.util.List;
import java.util.Locale;

/** Optional counters, read on the server thread only while /dust timings is active. */
final class TickProbe {
    private final TickPhases phases = new TickPhases();
    private ThreadMXBean threads;
    private List<GarbageCollectorMXBean> collectors = List.of();

    void start() {
        phases.clear();
        threads = ManagementFactory.getThreadMXBean();
        collectors = ManagementFactory.getGarbageCollectorMXBeans();
    }

    private long cpu() {
        return threads != null && threads.isCurrentThreadCpuTimeSupported() && threads.isThreadCpuTimeEnabled()
                ? threads.getCurrentThreadCpuTime() : -1;
    }

    private long gc() {
        if (collectors.isEmpty()) return -1;
        long total = 0;
        for (var collector : collectors) {
            long millis = collector.getCollectionTime();
            if (millis < 0) return -1;
            total += millis;
        }
        return total;
    }

    void begin(long now) { phases.begin(now, cpu(), gc()); }
    void end(long now) { phases.end(now, cpu(), gc()); }
    void clear() { phases.clear(); }

    void appendTo(StringBuilder message) {
        if (phases.ticks() == 0) return;
        message.append("\nserver cycles=").append(phases.cycles()).append(" | ms");
        append(message, "tick", phases.longestWork());
        if (phases.cycles() == 0) return;
        append(message, "gap", phases.longestGap());
        var cycle = phases.longestCycle();
        message.append(String.format(Locale.ROOT, "\ncycle #%d total=%.2f tick=%.2f gap=%.2f",
                cycle.work().tick(), cycle.nanos() / 1e6, cycle.work().nanos() / 1e6, cycle.gap().nanos() / 1e6));
    }

    private static void append(StringBuilder message, String name, TickPhases.Span span) {
        message.append(String.format(Locale.ROOT, "\n%s #%d max=%.2f cpu=%s gc=%s", name, span.tick(),
                span.nanos() / 1e6, span.cpuNanos() < 0 ? "n/a" : String.format(Locale.ROOT, "%.2f", span.cpuNanos() / 1e6),
                span.gcMillis() < 0 ? "n/a" : Long.toString(span.gcMillis())));
    }
}
