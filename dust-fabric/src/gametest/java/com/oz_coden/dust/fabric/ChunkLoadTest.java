package com.oz_coden.dust.fabric;

import java.lang.reflect.Method;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.concurrent.CompletableFuture;
import java.util.function.UnaryOperator;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.Registries;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ChunkMap;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.level.chunk.status.ChunkStatus;
import net.minecraft.world.level.levelgen.NoiseBasedChunkGenerator;

/** Load behavior in the test arena and paired generation with two extra control dimensions. */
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

    static void compare(GameTestHelper test, UnaryOperator<String> command) {
        var a = dimension(test, "terrain_a");
        var b = dimension(test, "terrain_b");
        var c = dimension(test, "terrain_c");
        var d = dimension(test, "terrain_d");
        int differences = 0;
        var samples = new ArrayList<BiomeTest.Sample>();
        var layers = new ArrayList<NoiseTest.Sample>();
        // Warm both generators and compare fresh neighborhoods. Cross over both
        // the order and the dimension running with inline dispatch enabled.
        try {
            for (int i = 0; i <= 4; i++) {
                var pos = new ChunkPos(-120 + i * 57, 450 - i * 101);
                String first = i == 0 ? "observe" : (i % 2 == 1 ? "off" : "on");
                String second = i == 0 ? "observe" : (i % 2 == 1 ? "on" : "off");
                var dimension = i <= 2 ? a : b;
                LevelChunk x;
                if (i == 0) {
                    x = generate(test, command, dimension, pos, first);
                } else {
                    var sample = NoiseTest.sample(pos, layers, () -> BiomeTest.sample(pos,
                            () -> generate(test, command, dimension, pos, first)));
                    samples.add(sample);
                    x = sample.chunk();
                }
                var y = generate(test, command, i <= 2 ? b : a, pos, second);
                differences += checkTerrain(test, x, y, "pair" + i);
                if (i == 1 || i == 3) {
                    // Vary one switch against the same all-off reference with identical request order.
                    String feature = i == 1 ? "biomes" : "noise";
                    String counts = i == 1 ? "cells=[1-9][0-9]* blocks=[1-9][0-9]*"
                            : "plain=[1-9][0-9]* smeared=[1-9][0-9]*";
                    for (String mode : new String[]{"verify", "on"}) {
                        command.apply(feature + " " + mode);
                        var result = generate(test, command, mode.equals("verify") ? c : d, pos, "off");
                        String report = command.apply(feature);
                        System.out.println("GameTest terrain " + report);
                        test.assertTrue(report.startsWith("Dust | " + feature + " " + mode + " | ")
                                && report.matches(".+" + counts + " mismatches=0"), report);
                        command.apply(feature + " off");
                        differences += checkTerrain(test, x, result, feature + "-" + mode);
                    }
                }
                if (i == 2) {
                    // This location also showed differences between two unmodified dispatches.
                    var z = generate(test, command, c, pos, "off");
                    var w = generate(test, command, d, pos, "off");
                    differences += checkTerrain(test, z, w, "off-off");
                    differences += checkTerrain(test, y, z, "control");
                }
            }
            test.assertTrue(differences == 0, "Block differences: " + differences);
            System.out.println("GameTest paired terrain matched at 5 positions");
            command.apply("loads off");
            BiomeTest.replay(command, samples);
            command.apply("biomes off");
            NoiseTest.replay(command, layers);
        } finally {
            command.apply("noise off");
            command.apply("biomes off");
            command.apply("loads off");
        }
    }

    private static ServerLevel dimension(GameTestHelper test, String name) {
        var id = Identifier.fromNamespaceAndPath("oz_coden_dust_test", name);
        var level = test.getLevel().getServer().getLevel(ResourceKey.create(Registries.DIMENSION, id));
        test.assertTrue(level != null && level.getChunkSource().getGenerator() instanceof NoiseBasedChunkGenerator,
                "Missing test noise generator for " + name);
        test.assertTrue(level.dimension().identifier().equals(id) && level.getSeed() == 0L,
                "Unexpected dimension or test seed for " + name);
        return level;
    }

    private static LevelChunk generate(GameTestHelper test, UnaryOperator<String> command, ServerLevel level,
                                       ChunkPos pos, String mode) {
        test.assertTrue(command.apply("loads " + mode).equals(expected(mode, 0, 0, 0)), "Stale load counters");
        test.assertTrue(!level.getChunkSource().hasChunk(pos.x(), pos.z()), "Chunk was already loaded");
        long start = System.nanoTime();
        // Neighboring feature steps can write to the same block. Give both worlds
        // the same feature request order without changing the production scheduler.
        for (int dz = -1; dz <= 1; dz++) {
            for (int dx = -1; dx <= 1; dx++) {
                level.getChunk(pos.x() + dx, pos.z() + dz, ChunkStatus.FEATURES, true);
            }
        }
        var chunk = level.getChunk(pos.x(), pos.z());
        long elapsed = System.nanoTime() - start;
        String report = command.apply("loads");
        System.out.println("GameTest loads noise x=" + pos.x() + " z=" + pos.z() + " ns=" + elapsed + " " + report);
        String expected = switch (mode) {
            case "on" -> expected("on", 529, 529, 0);
            case "observe" -> expected("observe", 529, 0, 529);
            default -> expected("off", 0, 0, 0);
        };
        test.assertTrue(report.equals(expected), report);
        return chunk;
    }

    private static String expected(String mode, int empty, int inline, int forwarded) {
        String counts = " empty=" + empty + " inline=" + inline + " forwarded=" + forwarded;
        return "Dust | loads " + mode + " | upgrade" + counts + " | parse" + counts;
    }

    private static int checkTerrain(GameTestHelper test, LevelChunk reference, LevelChunk actual, String name) {
        int count = 0;
        test.assertTrue(reference.getPos().equals(actual.getPos()), "Different coordinates");
        test.assertTrue(!reference.getHeightmaps().isEmpty() &&
                reference.getHeightmaps().size() == actual.getHeightmaps().size(), "Different heightmap counts");
        for (var entry : reference.getHeightmaps()) {
            var other = actual.getHeightmap(entry.getKey());
            test.assertTrue(other != null && Arrays.equals(entry.getValue().getRawData(), other.getRawData()),
                    "Heightmap mismatch for " + entry.getKey());
        }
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
                    if (++count <= 3) {
                        System.out.println("Block mismatch " + name + " section " + i + " at " + j + " "
                                + a.getBlockState(x, y, z) + " / " + b.getBlockState(x, y, z));
                    }
                }
                if (a.getBiome(x, y, z) != b.getBiome(x, y, z)) {
                    throw new AssertionError("Biome mismatch in section " + i + " at " + j);
                }
            }
        }
        System.out.println("GameTest terrain " + name + " discrepancies=" + count);
        return count;
    }
}
