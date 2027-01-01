package com.oz_coden.dust.fabric;

import com.google.common.collect.Comparators;
import it.unimi.dsi.fastutil.longs.LongOpenHashSet;
import it.unimi.dsi.fastutil.longs.LongSet;
import java.util.Comparator;
import java.util.List;
import java.util.function.UnaryOperator;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ChunkMap;
import net.minecraft.server.network.PlayerChunkSender;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.chunk.LevelChunk;

/** Exercises the actual private selection step on isolated senders, without a network client. */
final class SelectionTest {
    private record Batch(List<?> ready, LongSet remaining) {}

    private SelectionTest() {}

    static void check(GameTestHelper test, UnaryOperator<String> command) {
        var map = test.getLevel().getChunkSource().chunkMap;
        var arena = ChunkPos.containing(test.absolutePos(BlockPos.ZERO));
        var missing = new ChunkPos(arena.x() + 64, arena.z());
        test.assertTrue(map.getChunkToSend(arena.pack()) != null, "Arena not ready to send");
        test.assertTrue(map.getChunkToSend(missing.pack()) == null, "Expected an unavailable chunk");
        test.assertTrue(command.apply("selection").startsWith("Dust | selection off"), "Selection on by default");
        try {
            Batch blocked = compare(test, command, map, arena, missing, 256, 1.75f, false);
            test.assertTrue(blocked.ready.isEmpty() && blocked.remaining.size() == 256, "Backfilled a blocked slot");
            Batch ready = compare(test, command, map, arena, arena, 256, 1, false);
            test.assertTrue(ready.ready.size() == 1 && !ready.remaining.contains(arena.pack()), "Ready chunk retained");
            compare(test, command, map, arena, arena, 288, 9.75f, false);
            compare(test, command, map, arena, arena, 287, 9, false);
            compare(test, command, map, arena, arena, 512, 10, false);
            compare(test, command, map, arena, arena, 9, 9, false);
            compare(test, command, map, arena, arena, 256, 1, true);
            compare(test, command, map, arena, arena, 1, 1, false);
            compare(test, command, map, arena, missing, 1, 1, true);
            compare(test, command, map, arena, arena, 8, 8.75f, false);
            compare(test, command, map, arena, arena, 8, 7.75f, false);
            test.assertTrue(ChunkSelection.smallBatches() == 3, "Small queue coverage");
            String report = command.apply("selection");
            test.assertTrue(report.endsWith("checked=3 mismatches=0 applied=3"), report);
            System.out.println("GameTest selection: " + report);
            command.apply("reset");
            test.assertTrue(command.apply("selection").equals("Dust | selection on | checked=0 mismatches=0 applied=0"),
                    "Selection reset changed mode or retained samples");
            checkMismatch(test, command, arena);
            checkLimit(test, command, map, arena, missing);
        } catch (ReflectiveOperationException ex) {
            throw new AssertionError("Sender contract changed", ex);
        } finally {
            command.apply("selection off");
        }
    }

    private static void checkLimit(GameTestHelper test, UnaryOperator<String> command,
                                   ChunkMap map, ChunkPos arena, ChunkPos missing) throws ReflectiveOperationException {
        try {
            ServerOptions.apply(List.of("feature.selection=true", "network.sendLimit=1"));
            command.apply("reset");
            // The closest key is unavailable. A cap of one must leave every key pending,
            // including the otherwise ready arena. No backfill, even on a small queue.
            var capped = select(test, map, arena, missing, 8, 8.75f, false);
            test.assertTrue(capped.ready.isEmpty() && capped.remaining.size() == 8, "Backfilled capped batch");
            var ready = select(test, map, arena, arena, 8, 8.75f, false);
            test.assertTrue(ready.ready.size() == 1 && ready.remaining.size() == 7
                    && !ready.remaining.contains(arena.pack()), "Nearest chunk lost");
            test.assertTrue(!select(test, map, arena, missing, 8, 8.75f, true).ready.isEmpty(), "Local cap");
            test.assertTrue(ChunkSelection.quota(0, false, 8) == 0, "Increased vanilla credit");
            for (String mode : List.of("off", "verify")) {
                command.apply("selection " + mode);
                test.assertTrue(!select(test, map, arena, missing, 8, 8.75f, false).ready.isEmpty(), mode);
            }
            test.assertTrue(ChunkSelection.limitedBatches() == 2, "Unexpected capped batch count");
            command.apply("reset");
            test.assertTrue(ChunkSelection.limitedBatches() == 0, "Cap statistics retained");
        } finally {
            ServerOptions.apply(List.of());
        }
    }

    private static void checkMismatch(GameTestHelper test, UnaryOperator<String> command, ChunkPos center) {
        var pending = new LongOpenHashSet();
        for (int i = 0; i < 128; i++) pending.add(new ChunkPos(i, i).pack());
        var least = Comparators.least(1, Comparator.comparingInt((Long key) -> center.distanceSquared(key)));
        command.apply("selection verify");
        List<Long> different = List.of();
        Object result = ChunkSelection.collect(pending, 1, center, pending.longStream().boxed(), least,
                args -> different);
        test.assertTrue(result == different, "Verification replaced the reference result");
        test.assertTrue(command.apply("selection").equals("Dust | selection failed | checked=1 mismatches=1 applied=0"),
                "Mismatch failed to disable verification");
    }

    private static Batch compare(GameTestHelper test, UnaryOperator<String> command, ChunkMap map, ChunkPos arena,
                                 ChunkPos center, int size, float quota, boolean memory) throws ReflectiveOperationException {
        Batch expected = null;
        for (String mode : List.of("off", "verify", "on")) {
            test.assertTrue(command.apply("selection " + mode).startsWith("Dust | selection " + mode), mode);
            var batch = select(test, map, arena, center, size, quota, memory);
            if (expected == null) expected = batch;
            else test.assertTrue(expected.equals(batch), "Changed send selection in " + mode);
        }
        return expected;
    }

    private static Batch select(GameTestHelper test, ChunkMap map, ChunkPos arena, ChunkPos center,
                                int size, float quota, boolean memory) throws ReflectiveOperationException {
        var sender = new PlayerChunkSender(memory);
        var pending = PlayerChunkSender.class.getDeclaredField("pendingChunks");
        var budget = PlayerChunkSender.class.getDeclaredField("batchQuota");
        var select = PlayerChunkSender.class.getDeclaredMethod("collectChunksToSend", ChunkMap.class, ChunkPos.class);
        pending.setAccessible(true);
        budget.setAccessible(true);
        select.setAccessible(true);
        var keys = (LongSet) pending.get(sender);
        keys.add(size == 1 ? center.pack() : arena.pack());
        if (size > 1) keys.add(new ChunkPos(arena.x() + 64, arena.z()).pack());
        if (size == 8) {
            for (int i : new int[]{-1, 1}) {
                keys.add(new ChunkPos(arena.x() + i, arena.z()).pack());
                keys.add(new ChunkPos(arena.x(), arena.z() + i).pack());
            }
        }
        // Include ties near the arena and a distant unavailable key in every batch.
        for (int i = 0; keys.size() < size; i++) {
            keys.add(new ChunkPos(arena.x() + i % 17 - 8, arena.z() + i / 17 - 8).pack());
        }
        budget.setFloat(sender, quota);
        var batch = new Batch((List<?>) select.invoke(sender, map, center), keys);
        for (Object chunk : batch.ready) {
            test.assertTrue(!sender.isPending(((LevelChunk) chunk).getPos().pack()), "Sent chunk still pending");
        }
        test.assertTrue(keys.size() + batch.ready.size() == size, "Missing pending chunk");
        test.assertTrue(budget.getFloat(sender) == quota, "Modified send quota");
        return batch;
    }
}
