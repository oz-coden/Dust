package com.oz_coden.dust.comparison;

import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.Map;
import jdk.jfr.consumer.RecordedEvent;

/** Sample weights estimate allocation traffic, not retained bytes or object counts. */
final class AllocationSamples {
    static final String EVENT = "jdk.ObjectAllocationSample";
    private final Map<String, Long> weights = new HashMap<>();
    private final Map<Long, Integer> lastWindow = new HashMap<>();
    private int boundary;
    private long total;
    private int samples;

    void add(RecordedEvent event, int window) {
        // A thread's first weight can include work before recording or in the previous flush.
        var thread = event.getThread();
        if (thread == null || thread.getJavaThreadId() <= 0) {
            boundary++;
            return;
        }
        Integer previous = lastWindow.put(thread.getJavaThreadId(), window);
        if (previous == null || previous != window) {
            boundary++;
            return;
        }
        long weight = event.getLong("weight");
        String key = event.getClass("objectClass").getName() + " @ " + site(event);
        weights.merge(key, weight, Long::sum);
        total += weight;
        samples++;
    }

    private static String site(RecordedEvent event) {
        var trace = event.getStackTrace();
        if (trace == null) return "unknown";
        String first = null;
        for (var frame : trace.getFrames()) {
            if (!frame.isJavaFrame()) continue;
            var method = frame.getMethod();
            String owner = method.getType().getName();
            String name = owner + "." + method.getName();
            if (first == null) first = name;
            if (!owner.startsWith("net.minecraft.") && !owner.startsWith("com.oz_coden.dust.")) continue;
            // Attribute shared helpers to the reader, writer or buffer owner when visible.
            if (name.endsWith(".PalettedContainer.reencodeContents") || owner.endsWith(".DensityBuffer")
                    || owner.endsWith(".ScopedDensityBuffer") || owner.endsWith(".DensityBufferPool")) continue;
            return name;
        }
        return first == null ? "unknown" : first;
    }

    Map<String, Object> report() {
        var top = new LinkedHashMap<String, Long>();
        weights.entrySet().stream().sorted(Map.Entry.<String, Long>comparingByValue().reversed()
                .thenComparing(Map.Entry.comparingByKey())).limit(20).forEach(e -> top.put(e.getKey(), e.getValue()));
        return Map.of("samples", samples, "excluded", boundary, "weight", total, "top", top);
    }
}
