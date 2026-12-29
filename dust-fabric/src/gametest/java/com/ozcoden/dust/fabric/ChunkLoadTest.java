package com.ozcoden.dust.fabric;

import java.lang.reflect.Method;
import java.util.List;
import java.util.concurrent.CompletableFuture;
import java.util.function.UnaryOperator;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ChunkMap;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.chunk.LevelChunk;

/** Isolated inputs in the seed-zero flat GameTest dimension. */
final class ChunkLoadTest {
    private ChunkLoadTest() {}

    static void checkFresh(GameTestHelper test, UnaryOperator<String> command) {
        String report = command.apply("loads");
        System.out.println("GameTest loads fresh: " + report);
        test.assertTrue(report.equals(expected("on", 529, 529, 0)), report);
        // readChunk is also used to check for an existing full chunk before saving.
        // A direct call outside scheduleChunkLoad must not take the inline path.
        try {
            Method read = ChunkMap.class.getDeclaredMethod("readChunk", ChunkPos.class);
            read.setAccessible(true);
            var map = test.getLevel().getChunkSource().chunkMap;
            var pos = ChunkPos.containing(test.absolutePos(BlockPos.ZERO));
            var future = (CompletableFuture<?>) read.invoke(map, new ChunkPos(pos.x() - 64, pos.z()));
            future.join();
        } catch (ReflectiveOperationException ex) {
            throw new AssertionError("Chunk read contract changed", ex);
        }
        test.assertTrue(command.apply("loads").equals(report), "Unscoped read intercepted");
    }

    static BlockPos mark(LevelChunk chunk) {
        var pos = chunk.getPos();
        var marker = new BlockPos(pos.x() * 16 + 5, chunk.getMinY() + 20, pos.z() * 16 + 6);
        chunk.setBlockState(marker, Blocks.GOLD_BLOCK.defaultBlockState(), 0);
        return marker;
    }

    static void checkRestore(GameTestHelper test, UnaryOperator<String> command, LevelChunk chunk, BlockPos marker) {
        String report = command.apply("loads");
        System.out.println("GameTest loads restore: " + report);
        test.assertTrue(report.equals(expected("on", 0, 0, 9)), report);
        test.assertTrue(chunk.getBlockState(marker).is(Blocks.GOLD_BLOCK), "Saved marker lost");
    }

    static void compare(GameTestHelper test, UnaryOperator<String> command, ChunkPos anchor) {
        var level = test.getLevel();
        LevelChunk baseline = null;
        int offset = 0;
        // Warm up in observation mode. Alternate both orders on non-overlapping fresh neighborhoods.
        for (String mode : List.of("observe", "off", "on", "on", "off")) {
            test.assertTrue(command.apply("loads " + mode).equals(expected(mode, 0, 0, 0)), "Stale load counters");
            offset += 32;
            long start = System.nanoTime();
            var chunk = level.getChunk(anchor.x() + offset, anchor.z());
            long elapsed = System.nanoTime() - start;
            String report = command.apply("loads");
            System.out.println("GameTest loads comparison ns=" + elapsed + " " + report);
            String expected = switch (mode) {
                case "on" -> expected("on", 529, 529, 0);
                case "observe" -> expected("observe", 529, 0, 529);
                default -> expected("off", 0, 0, 0);
            };
            test.assertTrue(report.equals(expected), report);
            if (baseline == null) baseline = chunk;
            else checkTerrain(test, baseline, chunk);
        }
    }

    private static String expected(String mode, int empty, int inline, int forwarded) {
        String counts = " empty=" + empty + " inline=" + inline + " forwarded=" + forwarded;
        return "Dust | loads " + mode + " | upgrade" + counts + " | parse" + counts;
    }

    private static void checkTerrain(GameTestHelper test, LevelChunk reference, LevelChunk actual) {
        test.assertTrue(reference.getPersistedStatus() == actual.getPersistedStatus(), "Different chunk status");
        test.assertTrue(reference.getSections().length == actual.getSections().length, "Different section counts");
        for (int i = 0; i < actual.getSections().length; i++) {
            var a = reference.getSection(i);
            var b = actual.getSection(i);
            for (int j = 0; j < 4096; j++) {
                int x = j & 15;
                int z = (j >> 4) & 15;
                int y = j >> 8;
                if (a.getBlockState(x, y, z) != b.getBlockState(x, y, z)) {
                    throw new AssertionError("Block mismatch in section " + i + " at " + j);
                }
            }
            for (int j = 0; j < 64; j++) {
                int x = j & 3;
                int z = (j >> 2) & 3;
                int y = j >> 4;
                if (!a.getBiomes().get(x, y, z).equals(b.getBiomes().get(x, y, z))) {
                    throw new AssertionError("Biome mismatch in section " + i + " at " + j);
                }
            }
        }
    }
}
