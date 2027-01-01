package com.oz_coden.dust.fabric;

import com.oz_coden.dust.server.ServerFeature;
import java.io.IOException;
import java.io.RandomAccessFile;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.util.concurrent.atomic.AtomicBoolean;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerChunkEvents;
import net.fabricmc.fabric.api.gametest.v1.GameTest;
import net.minecraft.commands.CommandSource;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.server.permissions.PermissionSet;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.chunk.storage.RegionFileStorage;
import net.minecraft.world.level.chunk.storage.RegionStorageInfo;
import net.minecraft.world.level.chunk.storage.SerializableChunkData;

public final class ObserverTest {
    private static final class Sink implements CommandSource {
        private String reply = "";

        @Override public void sendSystemMessage(Component message) { reply = message.getString(); }
        @Override public boolean acceptsSuccess() { return true; }
        @Override public boolean acceptsFailure() { return true; }
        @Override public boolean shouldInformAdmins() { return false; }
    }

    private static String run(GameTestHelper test, String command, PermissionSet permissions) {
        var server = test.getLevel().getServer();
        Sink sink = new Sink();
        var source = server.createCommandSourceStack().withSource(sink).withPermission(permissions);
        server.getCommands().performPrefixedCommand(source, "dust " + command);
        return sink.reply;
    }

    @GameTest(maxTicks = 200)
    public void observe(GameTestHelper test) {
        var admin = PermissionSet.ALL_PERMISSIONS;
        String initial = run(test, "status", admin);
        test.assertTrue(initial.startsWith("Dust ") && initial.contains("samples="), "Missing Dust status");
        var automatic = ServerOptions.parse(java.util.List.of("preset=optimized"));
        test.assertTrue(ServerOptions.get().equals(automatic), "Missing-file profile");
        for (var feature : ServerFeature.values()) {
            String state = automatic.enabled().contains(feature.id()) ? "on" : "off";
            test.assertTrue(initial.contains(" | " + feature.id() + "=" + state), initial);
        }
        ServerOptions.apply(java.util.List.of());
        HookChecks.check(cmd -> run(test, cmd, admin));
        test.assertTrue(!run(test, "hooks", PermissionSet.NO_PERMISSIONS).startsWith("Dust |"), "Hooks access");
        test.assertTrue(run(test, "config reload", admin).contains("preset=optimized")
                && ServerOptions.get().equals(automatic), "Default profile");
        ServerOptions.apply(java.util.List.of());
        test.assertTrue(!run(test, "config reload", PermissionSet.NO_PERMISSIONS).startsWith("Dust |"), "Config access");
        test.assertTrue(run(test, "reset", admin).contains("samples cleared"), "Reset failed");
        test.assertTrue(run(test, "stats", admin).contains("no completed ticks"), "Reset left samples");
        test.assertTrue(run(test, "timings start", admin).contains("timings started"), "Tick capture failed");
        test.assertTrue(run(test, "trace start", admin).contains("trace active ticks=0"), "Trace start");
        run(test, "pacing observe", admin);
        test.runAfterDelay(6, () -> {
            String trace = run(test, "trace start", admin);
            test.assertTrue(trace.matches("Dust .+trace active ticks=[1-9][0-9]* dropped=0 .+"), trace);
            String first = run(test, "trace 1", admin);
            test.assertTrue(first.contains(" #1 serverTick=") && first.contains(" eager_save="), first);
            var samples = TraceProfile.snapshot();
            test.assertTrue(samples.stream().anyMatch(row -> row.saveQueue() >= 0
                    && row.nanos(com.oz_coden.dust.monitor.TickTrace.Stage.CHUNKS) > 0), trace);
            String frozen = run(test, "trace stop", admin);
            test.assertTrue(frozen.equals(run(test, "trace", admin)), "Stopped trace changed");
            String pacing = run(test, "pacing", admin);
            test.assertTrue(pacing.matches(".*ticks=[1-9][0-9]* .*"), pacing);
            run(test, "pacing off", admin);
            test.assertTrue(run(test, "timings start", admin).contains("already active"), "Lost capture");
            String phases = run(test, "timings stop", admin);
            test.assertTrue(phases.matches("(?s).*server cycles=[1-9][0-9]* .*tick #.+ cpu=.+ gc=.+ holders=.+gap #.+ submitMs=.+cycle #.+"),
                    phases);
            test.assertTrue(run(test, "timings", admin).equals(phases), "Tick report changed after stop");
            run(test, "reset", admin);
            test.assertTrue(TraceProfile.snapshot().isEmpty() && run(test, "trace", admin).contains("stopped ticks=0"),
                    "Trace survived reset");
            test.assertTrue(!run(test, "timings", admin).contains("server cycles="), "Old cycle survived reset");
            test.runAfterDelay(2, () -> checkCommands(test, admin));
        });
    }

    private static void checkCommands(GameTestHelper test, PermissionSet admin) {
        for (String cmd : new String[]{"selection", "selection on", "selection off", "selection verify",
                "loads", "loads off", "loads observe", "loads on",
                "biomes", "biomes off", "biomes verify", "biomes on",
                "noise", "noise off", "noise verify", "noise on",
                "ranges", "ranges on", "ranges off",
                "paths", "paths verify", "paths on", "paths off",
                "walk", "walk verify", "walk on", "walk off",
                "goals", "goals verify", "goals on", "goals off",
                "contacts", "contacts verify", "contacts on", "contacts off",
                "collisions", "collisions verify", "collisions on", "collisions off",
                "items", "items verify", "items on", "items off",
                "candidates", "candidates verify", "candidates on", "candidates off",
                "slots", "slots verify", "slots on", "slots off",
                "entities", "entities start", "entities stop",
                "uniform", "uniform off", "uniform on", "uniform verify",
                "pacing", "pacing observe", "pacing adaptive", "pacing on", "pacing off",
                "blend", "blend off", "blend verify", "blend on",
                "palettes", "palettes off", "palettes verify", "palettes on",
                "status", "stats", "chunks", "timings", "timings start",
                "timings autosave", "timings stop", "trace", "trace 1", "trace start", "trace stop", "reset"}) {
            test.assertTrue(!run(test, cmd, PermissionSet.NO_PERMISSIONS).startsWith("Dust |"),
                    "Unprivileged access to " + cmd);
        }
        String stats = run(test, "stats", admin);
        test.assertTrue(stats.matches("Dust .+samples=[1-9][0-9]* .+p95=.+estimated slack=.+"), stats);
        SelectionTest.check(test, cmd -> run(test, cmd, admin));
        BiomeTest.check(test, cmd -> run(test, cmd, admin));
        NoiseTest.check(test, cmd -> run(test, cmd, admin));
        BlendTest.check(test, cmd -> run(test, cmd, admin));
        PaletteTest.check(test, cmd -> run(test, cmd, admin));
        UniformTest.check(test, cmd -> run(test, cmd, admin));
        PackingTest.check(test, cmd -> run(test, cmd, admin));
        RangeTest.check(test, cmd -> run(test, cmd, admin));
        checkChunks(test, admin);
    }

    private static void checkChunks(GameTestHelper test, PermissionSet admin) {
        var level = test.getLevel();
        var center = ChunkPos.containing(test.absolutePos(BlockPos.ZERO));
        // Exclude the initial test arena's outstanding saves from this workload.
        level.getChunkSource().save(true);
        run(test, "reset", admin);
        test.assertTrue(run(test, "timings", admin).startsWith("Dust | timings stopped"), "Profiling on at reset");
        test.assertTrue(run(test, "timings start", admin).contains("timings started"), "Profile start failed");
        test.assertTrue(run(test, "loads on", admin).startsWith("Dust | loads on"), "Load mode failed");
        test.assertTrue(run(test, "ranges on", admin).contains("ranges on | grid3=0 grid5=0 fallback=0"), "Range mode");
        // Keep well outside the generation dependencies of the forced GameTest area.
        long start = System.nanoTime();
        var chunk = level.getChunk(center.x() + 32, center.z());
        long fresh = System.nanoTime() - start;
        String loaded = run(test, "chunks", admin);
        test.assertTrue(loaded.matches("Dust .+generated=[1-9][0-9]* .+"), loaded);
        String generation = run(test, "timings stop", admin);
        System.out.println("GameTest fresh getChunk ns=" + fresh + "\n" + generation);
        test.assertTrue(generation.matches("(?s).*server chunks batches=[1-9][0-9]* holders=[1-9][0-9]* "
                + "holderMs=.+ submits=[1-9][0-9]* submitMs=.+"), generation);
        checkProfile(test, generation, "initial_load", "terrain", "full", "region_empty");

        String ranges = run(test, "ranges", admin);
        test.assertTrue(ranges.matches("Dust .+ranges on .+grid3=[1-9][0-9]* grid5=[0-9]+ fallback=0"), ranges);
        run(test, "ranges off", admin);
        ChunkLoadTest.checkFresh(test, cmd -> run(test, cmd, admin));
        // Force a save only in the disposable GameTest world. Read the saved NBT via the I/O worker.
        run(test, "timings start", admin);
        var marker = ChunkLoadTest.mark(chunk);
        chunk.markUnsaved();
        level.getServer().saveAllChunks(true, true, true);
        var pos = chunk.getPos();
        var saved = level.getChunkSource().chunkMap.read(pos).join().orElseThrow();
        test.assertTrue(saved.getInt(SerializableChunkData.X_POS_TAG).orElseThrow() == pos.x()
                && saved.getInt(SerializableChunkData.Z_POS_TAG).orElseThrow() == pos.z(), "Wrong saved chunk");
        String report = run(test, "chunks", admin);
        System.out.println("GameTest after generation and flush: " + report);
        test.assertTrue(report.matches("Dust .+reads=[1-9][0-9]* .+writes=[1-9][0-9]* recordBytes=[1-9][0-9]* .+"
                + "saves=1 flushes=1 last=.+"), report);
        String profile = run(test, "timings stop", admin);
        System.out.println("GameTest flush and readback\n" + profile);
        checkProfile(test, profile, "region_read", "save_copy", "save_tag", "save_request", "region_write", "save_worlds");
        test.assertTrue(run(test, "timings", admin).equals(profile), "Stopped timings changed");
        run(test, "reset", admin);
        test.assertTrue(!run(test, "timings", admin).contains(" n="), "Stale timings after reset");
        String cleared = run(test, "chunks", admin);
        test.assertTrue(cleared.contains("generated=0 existing=0 unloaded=0")
                && cleared.contains("writes=0 recordBytes=0") && cleared.endsWith("saves=0 flushes=0"), cleared);
        try {
            for (String type : new String[]{"entities", "poi", "chunk"}) checkRegion(test, admin, type);
        } catch (IOException ex) {
            throw new UncheckedIOException(ex);
        }

        // Wait for the game's temporary chunk ticket to expire before requesting the same chunk.
        var unloaded = new AtomicBoolean();
        ServerChunkEvents.CHUNK_UNLOAD.register((world, removed) -> {
            if (pos.equals(removed.getPos())) unloaded.set(true);
        });
        // Give the accelerated test server time to drain the unload queue.
        test.startSequence().thenIdle(6)
                .thenWaitUntil(() -> {
                    if (!unloaded.get()) level.getChunkSource().tick(() -> true, false);
                    test.assertTrue(unloaded.get(), "Waiting for unload " + level.getChunkSource().getChunkDebugData(pos));
                })
                .thenExecute(() -> {
                    String before = run(test, "chunks", admin);
                    test.assertTrue(before.matches(".*unloaded=[1-9][0-9]* .+"), before);
                    // Drain saves caused by unloading before timing the revisit.
                    level.getChunkSource().save(true);
                    run(test, "reset", admin);
                    run(test, "timings start", admin);
                    long reentry = System.nanoTime();
                    var restored = level.getChunk(pos.x(), pos.z());
                    long revisit = System.nanoTime() - reentry;
                    String reloaded = run(test, "chunks", admin);
                    System.out.println("GameTest after reload: " + reloaded);
                    test.assertTrue(reloaded.matches(".*generated=0 existing=[1-9][0-9]* .+"), reloaded);
                    String restore = run(test, "timings stop", admin);
                    System.out.println("GameTest revisit getChunk ns=" + revisit + "\n" + restore);
                    checkProfile(test, restore, "initial_load", "restore", "region_read");
                    test.assertTrue(!restore.contains("\nfull n="), restore);
                    ChunkLoadTest.checkRestore(test, cmd -> run(test, cmd, admin), restored, marker);
                    ChunkLoadTest.compare(test, cmd -> run(test, cmd, admin));
                    MobPathTest.check(test, cmd -> run(test, cmd, admin));
                    SpawnTest.check(test);
                    WalkTest.check(test, cmd -> run(test, cmd, admin));
                    EntityTest.check(test, cmd -> run(test, cmd, admin));
                    GoalLocksTest.check(test, cmd -> run(test, cmd, admin));
                    BlockContactsTest.check(test, cmd -> run(test, cmd, admin));
                    CollisionBoxesTest.check(test, cmd -> run(test, cmd, admin));
                    RestingItemsTest.check(test, cmd -> run(test, cmd, admin));
                    ItemCandidatesTest.check(test, cmd -> run(test, cmd, admin));
                    TuningTest.check(test);
                    ReplayChecks.check(test);
                    ActiveAreaTest.check(test);
                    FluidSpreadTest.check(test);
                    ItemSleepTest.check(test);
                    BatchTest.check(test);
                    EmptySlotTest.check(test, cmd -> run(test, cmd, admin));
                    SaveTest.check(test, cmd -> run(test, cmd, admin));
                }).thenSucceed();
    }

    private static void checkProfile(GameTestHelper test, String report, String... expected) {
        test.assertTrue(report.startsWith("Dust | timings stopped") && report.contains("failed=0 skipped=0"), report);
        for (String stage : expected) {
            test.assertTrue(report.contains("\n" + stage + " n="), "Missing " + stage + " in " + report);
        }
    }

    private static void checkRegion(GameTestHelper test, PermissionSet admin, String type) throws IOException {
        var folder = Files.createTempDirectory("dust-region-");
        var file = folder.resolve("r.0.0.mca");
        var info = new RegionStorageInfo("test", test.getLevel().dimension(), type);
        var pos = new ChunkPos(0, 0);
        var tag = new CompoundTag();
        tag.putInt("marker", 42);
        try {
            try (var storage = new RegionFileStorage(info, folder, false)) {
                test.assertTrue(storage.read(pos) == null, "Expected empty region");
                storage.write(pos, tag);
                test.assertTrue(tag.equals(storage.read(pos)), "Region round trip failed");
            }
            // Compare against the independent, on-disk length of the first region record.
            try (var region = new RandomAccessFile(file.toFile(), "r")) {
                long sector = region.readInt() >>> 8;
                region.seek(sector * 4096);
                int bytes = region.readInt() + Integer.BYTES;
                String stats = run(test, "chunks", admin);
                String expected = type.equals("chunk")
                        ? "reads=1 empty=1 writes=1 recordBytes=" + bytes + " "
                        : "reads=0 empty=0 writes=0 recordBytes=0 ";
                test.assertTrue(stats.contains(expected), type + " " + stats);
            }
        } finally {
            Files.deleteIfExists(file);
            Files.deleteIfExists(folder);
        }
    }
}
