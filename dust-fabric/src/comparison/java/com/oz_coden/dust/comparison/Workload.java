package com.oz_coden.dust.comparison;

import com.google.gson.Gson;
import java.io.IOException;
import java.lang.management.ManagementFactory;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Instant;
import java.util.LinkedHashMap;
import java.util.List;
import net.fabricmc.fabric.api.gametest.v1.GameTest;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.commands.CommandSource;
import net.minecraft.core.registries.Registries;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerChunkCache;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.permissions.PermissionSet;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.level.levelgen.NoiseBasedChunkGenerator;

/** Loaded in a separate GameTestServer for each case, including the no-Dust control. */
public final class Workload {
    private static final List<String> SWITCHES = List.of("noise", "biomes", "loads", "selection", "palettes", "uniform", "blend", "ranges", "paths", "walk", "goals", "contacts", "collisions", "items", "candidates", "slots");

    private static final class Sink implements CommandSource {
        String reply = "";
        @Override public void sendSystemMessage(Component message) { reply = message.getString(); }
        @Override public boolean acceptsSuccess() { return true; }
        @Override public boolean acceptsFailure() { return true; }
        @Override public boolean shouldInformAdmins() { return false; }
    }

    private static String run(GameTestHelper test, String command) {
        var server = test.getLevel().getServer();
        var sink = new Sink();
        var source = server.createCommandSourceStack().withSource(sink).withPermission(PermissionSet.ALL_PERMISSIONS);
        server.getCommands().performPrefixedCommand(source, "dust " + command);
        if (!sink.reply.startsWith("Dust |")) throw new AssertionError("Missing command " + command);
        return sink.reply;
    }

    @GameTest(maxTicks = 200)
    public void compare(GameTestHelper test) {
        test.runAfterDelay(6, () -> {
            try {
                measure(test);
                test.succeed();
            } catch (IOException | ReflectiveOperationException ex) {
                throw new AssertionError(ex);
            }
        });
    }

    private static void measure(GameTestHelper test) throws IOException, ReflectiveOperationException {
        String mode = System.getProperty("dust.compare");
        boolean dust = !"fabric".equals(mode);
        var loader = FabricLoader.getInstance();
        if (dust != loader.isModLoaded("oz_coden_dust") || loader.isModLoaded("oz_coden_dust_test")
                || dust != (Workload.class.getResource("/com/oz_coden/dust/fabric/DustServer.class") != null)) {
            throw new AssertionError("Unexpected mods for " + mode);
        }
        var result = new LinkedHashMap<String, Object>();
        result.put("mode", mode);
        result.put("dust", dust);
        result.put("java", Runtime.version().toString());
        result.put("arch", System.getProperty("os.arch"));
        result.put("processors", Runtime.getRuntime().availableProcessors());
        result.put("maxHeap", Runtime.getRuntime().maxMemory());
        for (String mod : List.of("minecraft", "fabricloader", "fabric-api")) {
            result.put(mod, loader.getModContainer(mod).orElseThrow().getMetadata().getVersion().getFriendlyString());
        }
        var id = Identifier.fromNamespaceAndPath("oz_coden_dust_test", "terrain_a");
        var level = test.getLevel().getServer().getLevel(ResourceKey.create(Registries.DIMENSION, id));
        if (level == null || level.getSeed() != 0L || !(level.getChunkSource().getGenerator() instanceof NoiseBasedChunkGenerator)) {
            throw new AssertionError("Expected normal test terrain, seed 0");
        }
        boolean structures = level.getServer().getWorldGenSettings().options().generateStructures();
        if (structures != Boolean.getBoolean("dust.compare.structures")) {
            throw new AssertionError("Wrong world options");
        }
        result.put("structures", structures);
        var route = List.of(new ChunkPos(-63, 349), new ChunkPos(-6, 248),
                new ChunkPos(51, 147), new ChunkPos(108, 46));
        if (Boolean.getBoolean("dust.compare.reopen")) {
            if (dust) throw new AssertionError("Cold read must run without Dust");
            result.put("audit", SaveAudit.scan(level, route));
            result.put("terrain", SaveAudit.reload(level, route));
            Files.writeString(Path.of("reopened.json"), new Gson().toJson(result));
            return;
        }
        if (dust) {
            if (Boolean.getBoolean("dust.compare.audit") && mode.equals("all")
                    && !run(test, "pacing adaptive").startsWith("Dust | pacing adaptive |")) {
                throw new AssertionError("Cannot configure save pacing");
            }
            if (Boolean.getBoolean("dust.compare.audit") && (mode.equals("all") || mode.equals("verify"))) {
                String state = mode.equals("all") ? "on" : "verify";
                run(test, "packing " + state);
                run(test, "ores " + state);
            }
            for (String name : SWITCHES) {
                boolean on = mode.equals(name) || mode.equals("all");
                boolean verify = mode.equals("verify") && (name.equals("palettes") || name.equals("uniform")
                        || name.equals("blend") || name.equals("paths") || name.equals("walk")
                        || name.equals("goals") || name.equals("contacts") || name.equals("collisions") || name.equals("items") || name.equals("candidates") || name.equals("slots"));
                String state = verify ? "verify" : on ? "on" : "off";
                if (!run(test, name + " " + state).startsWith("Dust | " + name + " " + state + " |")) {
                    throw new AssertionError("Cannot configure " + name);
                }
            }
        }
        var source = level.getChunkSource();
        Terrain.generate(level, new ChunkPos(-120, 450));
        drain(source);
        if (dust) run(test, "reset");
        boolean profile = "profile".equals(mode);
        var chunks = new LevelChunk[route.size()];
        try (var samples = profile ? new GenerationSamples() : null) {
            if (profile) run(test, "timings start");
            runRoute(level, route, chunks, samples, result);
            if (profile) {
                result.put("stages", run(test, "timings stop"));
                result.put("execution", samples.report());
            }
        }

        var hashes = new LinkedHashMap<String, String>();
        for (var chunk : chunks) {
            Terrain.checkSaved(level, chunk);
            var pos = chunk.getPos();
            hashes.put(pos.x() + "," + pos.z(), Terrain.fingerprint(level, chunk));
        }
        result.put("terrain", hashes);
        result.put("readbacks", hashes.size());
        result.put("sendNs", SendQueue.measure(test));
        result.put("batches", SendQueue.BATCHES);
        var counters = new LinkedHashMap<String, String>();
        if (dust) {
            for (String name : SWITCHES) counters.put(name, run(test, name));
            result.put("chunks", run(test, "chunks"));
            if (Boolean.getBoolean("dust.compare.audit")) {
                result.put("packing", run(test, "packing"));
                result.put("ores", run(test, "ores"));
            }
        }
        result.put("counters", counters);
        if (Boolean.getBoolean("dust.compare.audit")) result.put("audit", SaveAudit.scan(level, route));
        Files.writeString(Path.of("workload.json"), new Gson().toJson(result));
    }

    // No hashing, reporting or queue probes before the final flush.
    private static void runRoute(ServerLevel level, List<ChunkPos> route,
                                 LevelChunk[] chunks, GenerationSamples samples, LinkedHashMap<String, Object> result) {
        var source = level.getChunkSource();
        long[] generation = new long[chunks.length];
        int[] originals = new int[chunks.length];
        for (var pos : route) {
            if (source.hasChunk(pos.x(), pos.z())) throw new AssertionError("Already loaded " + pos);
        }
        var os = (com.sun.management.OperatingSystemMXBean) ManagementFactory.getOperatingSystemMXBean();
        var runtime = ManagementFactory.getRuntimeMXBean();
        var threads = (com.sun.management.ThreadMXBean) ManagementFactory.getThreadMXBean();
        if (!threads.isThreadAllocatedMemorySupported() || !threads.isThreadAllocatedMemoryEnabled()) {
            throw new AssertionError("HotSpot thread allocation counters required for comparison");
        }
        long writes = writtenBytes();
        long gc = gcMillis();
        long cpu = os.getProcessCpuTime();
        // Only the diagnostic pass splits the save burst. Its observer tracks at most
        // 2,048 outstanding callbacks, while four disjoint neighborhoods contain 2,116 chunks.
        int interval = samples != null ? 2 : chunks.length;
        long drainNanos = 0;
        long startUptime = runtime.getUptime();
        long allocated = threads.getTotalThreadAllocatedBytes();
        long onServer = threads.getCurrentThreadAllocatedBytes();
        long start = System.nanoTime();
        for (int i = 0; i < chunks.length; i++) {
            Instant begin = samples == null ? null : Instant.now();
            long before = System.nanoTime();
            var chunk = Terrain.generate(level, route.get(i));
            generation[i] = System.nanoTime() - before;
            if (samples != null) samples.requestedSince(begin);
            if (!chunk.getPos().equals(route.get(i))) throw new AssertionError("Wrong center");
            chunks[i] = chunk;
            originals[i] = Block.getId(chunk.getBlockState(Terrain.marker(chunk)));
            Terrain.mark(chunk);
            if ((i + 1) % interval == 0) {
                long flush = System.nanoTime();
                drain(source);
                drainNanos += System.nanoTime() - flush;
            }
        }
        long end = System.nanoTime();
        onServer = threads.getCurrentThreadAllocatedBytes() - onServer;
        allocated = threads.getTotalThreadAllocatedBytes() - allocated;
        long endUptime = runtime.getUptime();
        cpu = os.getProcessCpuTime() - cpu;
        gc = gcMillis() - gc;
        long after = writtenBytes();
        result.put("generationNs", generation);
        result.put("originals", originals);
        result.put("drainNs", drainNanos);
        result.put("drainInterval", interval);
        result.put("throughFlushNs", end - start);
        result.put("cpuNs", cpu);
        result.put("gcMillis", gc);
        result.put("allocatedBytes", allocated);
        result.put("serverAllocatedBytes", onServer);
        result.put("startUptimeMs", startUptime);
        result.put("endUptimeMs", endUptime);
        if (writes >= 0 && after >= writes) result.put("writeBytes", after - writes);
    }

    // A save alone can leave partially generated neighbors queued until shutdown.
    // Advance only the disposable dimension's chunk manager until temporary tickets
    // expire, then synchronize the region worker before stopping the clock.
    private static void drain(ServerChunkCache source) {
        long start = System.nanoTime();
        do {
            source.tick(() -> true, false);
            for (int i = 0; i < 1024 && source.pollTask(); i++) {
                // The chunk executor also processes completed worker callbacks.
            }
            if (System.nanoTime() - start > 120_000_000_000L) {
                throw new AssertionError("Chunk drain timed out with " + source.getLoadedChunksCount() + " loaded");
            }
        } while (source.chunkMap.hasWork() || source.getPendingTasksCount() > 0);
        source.save(true);
        if (source.getLoadedChunksCount() != 0 || source.chunkMap.hasWork() || source.getPendingTasksCount() != 0) {
            throw new AssertionError("Unfinished chunk work after flush");
        }
    }

    private static long gcMillis() {
        return ManagementFactory.getGarbageCollectorMXBeans().stream()
                .mapToLong(bean -> Math.max(0L, bean.getCollectionTime())).sum();
    }

    private static long writtenBytes() {
        try {
            for (String line : Files.readAllLines(Path.of("/proc/self/io"))) {
                if (line.startsWith("write_bytes:")) return Long.parseLong(line.substring(12).strip());
            }
        } catch (IOException ignored) {
            // The process write counter is optional outside Linux.
        }
        return -1;
    }
}
