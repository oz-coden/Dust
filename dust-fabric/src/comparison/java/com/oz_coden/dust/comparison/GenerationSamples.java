package com.oz_coden.dust.comparison;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import jdk.jfr.Recording;
import jdk.jfr.consumer.RecordingFile;

/** Sample only in the separate diagnostic process. Keep the nearest worldgen frame per stack. */
final class GenerationSamples implements AutoCloseable {
    private record Window(Instant start, Instant end) {}

    private final Recording recording = new Recording();
    private final List<Window> requests = new ArrayList<>();

    GenerationSamples() {
        recording.enable("jdk.ExecutionSample").withPeriod(Duration.ofMillis(5));
        recording.setMaxSize(32L * 1024 * 1024);
        recording.start();
    }

    void requestedSince(Instant start) {
        requests.add(new Window(start, Instant.now()));
    }

    Map<String, Object> report() throws IOException {
        recording.stop();
        var path = Path.of("generation.jfr");
        try {
            recording.dump(path);
            return read(path);
        } finally {
            Files.deleteIfExists(path);
        }
    }

    private Map<String, Object> read(Path path) throws IOException {
        int total = 0;
        var counts = new HashMap<String, Integer>();
        try (var file = new RecordingFile(path)) {
            while (file.hasMoreEvents()) {
                var sample = file.readEvent();
                if (!"jdk.ExecutionSample".equals(sample.getEventType().getName())) continue;
                var time = sample.getStartTime();
                if (requests.stream().noneMatch(w -> !time.isBefore(w.start) && time.isBefore(w.end))) continue;
                total++;
                if (sample.getStackTrace() == null) continue;
                for (var frame : sample.getStackTrace().getFrames()) {
                    if (!frame.isJavaFrame()) continue;
                    var method = frame.getMethod();
                    String type = method.getType().getName();
                    if (type.startsWith("net.minecraft.world.level.levelgen.")) {
                        counts.merge(type + "." + method.getName(), 1, Integer::sum);
                        break;
                    }
                }
            }
        }
        var top = new LinkedHashMap<String, Integer>();
        counts.entrySet().stream().sorted(Map.Entry.<String, Integer>comparingByValue().reversed()
                .thenComparing(Map.Entry.comparingByKey())).limit(10).forEach(e -> top.put(e.getKey(), e.getValue()));
        return Map.of("samples", total, "worldgen", counts.values().stream().mapToInt(Integer::intValue).sum(),
                "top", top);
    }

    @Override public void close() {
        recording.close();
    }
}
