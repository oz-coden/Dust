package com.ozcoden.dust.fabric;

import io.netty.buffer.Unpooled;
import java.lang.management.ManagementFactory;
import java.util.ArrayList;
import java.util.List;
import java.util.function.UnaryOperator;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Holder;
import net.minecraft.core.registries.Registries;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.biome.CachedChunkBiomeResolver;
import net.minecraft.world.level.biome.NoiseBiomeResolver;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.level.chunk.PalettedContainer;

/** Exercise Minecraft's section fill on new containers without editing the arena. */
final class BiomeTest {
    private static final int SECTIONS = 96;

    private BiomeTest() {}

    static void check(GameTestHelper test, UnaryOperator<String> command) {
        var level = test.getLevel();
        var chunk = level.getChunkAt(test.absolutePos(BlockPos.ZERO));
        var registry = level.registryAccess().lookupOrThrow(Registries.BIOME);
        var values = registry.listElements().limit(8).toList();
        test.assertTrue(values.size() == 8, "Expected eight separate biomes");
        NoiseBiomeResolver mixed = (x, y, z) -> values.get(((x & 1) << 2) | ((y & 1) << 1) | (z & 1));
        int boundary = (chunk.getPos().getMinBlockX() >> 2) + 2;
        NoiseBiomeResolver split = (x, y, z) -> values.get(x < boundary ? 0 : 1);
        try {
            for (long seed : new long[]{0, -1, 0x32dbeaa91cL}) {
                var resolver = new CachedChunkBiomeResolver(chunk, mixed, seed);
                command.apply("biomes off");
                var expected = fill(chunk, resolver, 0);
                for (String mode : List.of("verify", "on")) {
                    command.apply("biomes " + mode);
                    compare(expected, fill(chunk, resolver, 0));
                    String report = command.apply("biomes");
                    test.assertTrue(report.equals("Dust | biomes " + mode
                            + " | cells=125 blocks=4096 mismatches=0"), report);
                    command.apply("reset");
                    test.assertTrue(command.apply("biomes").equals("Dust | biomes " + mode
                            + " | cells=0 blocks=0 mismatches=0"), "Reset changed mode or kept counters");
                }
            }
            var uniform = new CachedChunkBiomeResolver(chunk, (x, y, z) -> values.getFirst(), 7);
            fill(chunk, uniform, 0);
            test.assertTrue(command.apply("biomes").endsWith("cells=0 blocks=0 mismatches=0"), "Uniform section intercepted");
            checkMismatch(test, command, chunk, mixed);
            measure(command, chunk, "split", split);
            measure(command, chunk, "mixed", mixed);
        } finally {
            command.apply("biomes off");
        }
    }

    private static void checkMismatch(GameTestHelper test, UnaryOperator<String> command,
                                      LevelChunk chunk, NoiseBiomeResolver source) {
        var resolver = new CachedChunkBiomeResolver(chunk, source, 37);
        command.apply("biomes verify");
        var session = BiomeUpscale.active();
        var cell = session.acquire();
        try {
            test.assertTrue(session.acquire() == null, "Re-entry reused an active cell");
            for (int c = 0; c < 8; c++) cell.corner(c, 0, 0, 0, 0);
            // No real corner can resolve to this empty slot. A verifier must not write to the null target.
            @SuppressWarnings("unchecked")
            var wrong = (Holder<Biome>[]) new Holder<?>[1];
            boolean fallback = session.useOriginal(cell, resolver, wrong, null, chunk.getPos().getMinBlockX(),
                    chunk.getMinY(), chunk.getPos().getMinBlockZ(), 0, 0, 0, 1, 1, 1);
            test.assertTrue(fallback && BiomeUpscale.active() == null
                    && command.apply("biomes").endsWith("cells=0 blocks=0 mismatches=1"), "Mismatch did not disable");
        } finally {
            session.release();
        }
    }

    private static PalettedContainer<Holder<Biome>> fill(LevelChunk chunk, CachedChunkBiomeResolver resolver, int i) {
        int section = i % chunk.getSections().length;
        return resolver.fillSection(chunk.getSection(section).getBiomes(), chunk.getPos().getMinBlockX(),
                chunk.getMinY() + section * 16, chunk.getPos().getMinBlockZ());
    }

    private static void compare(PalettedContainer<Holder<Biome>> expected, PalettedContainer<Holder<Biome>> actual) {
        var a = new FriendlyByteBuf(Unpooled.buffer());
        var b = new FriendlyByteBuf(Unpooled.buffer());
        try {
            expected.write(a);
            actual.write(b);
            if (!a.equals(b)) throw new AssertionError("Biome palette encoding differs");
        } finally {
            a.release();
            b.release();
        }
        for (int i = 0; i < 4096; i++) {
            int x = i & 15;
            int y = i >> 8;
            int z = (i >> 4) & 15;
            if (expected.get(x, y, z) != actual.get(x, y, z)) {
                throw new AssertionError("Biome mismatch at " + x + ", " + y + ", " + z);
            }
        }
    }

    private static void measure(UnaryOperator<String> command, LevelChunk chunk, String label, NoiseBiomeResolver source) {
        var resolver = new CachedChunkBiomeResolver(chunk, source, 1789L);
        var clock = ManagementFactory.getThreadMXBean();
        boolean cpu = clock.isCurrentThreadCpuTimeSupported() && clock.isThreadCpuTimeEnabled();
        for (int pair = -6; pair < 8; pair++) {
            var first = (pair & 1) == 0 ? "off" : "on";
            var second = (pair & 1) == 0 ? "on" : "off";
            var results = new ArrayList<PalettedContainer<Holder<Biome>>>(2 * SECTIONS);
            for (var mode : List.of(first, second)) {
                command.apply("biomes " + mode);
                long start = cpu ? clock.getCurrentThreadCpuTime() : System.nanoTime();
                for (int i = 0; i < SECTIONS; i++) results.add(fill(chunk, resolver, i));
                long elapsed = (cpu ? clock.getCurrentThreadCpuTime() : System.nanoTime()) - start;
                String report = command.apply("biomes");
                int cells = label.equals("mixed") ? 125 : 25;
                int blocks = label.equals("mixed") ? 4096 : 1024;
                int count = mode.equals("on") ? SECTIONS : 0;
                if (!report.equals("Dust | biomes " + mode + " | cells=" + cells * count + " blocks="
                        + blocks * count + " mismatches=0")) throw new AssertionError(report);
                if (pair >= 0) {
                    System.out.println("GameTest biomes " + label + " pair=" + pair + " cpu=" + cpu
                            + " ns=" + elapsed + " " + report);
                }
            }
            for (int i = 0; i < SECTIONS; i++) compare(results.get(i), results.get(i + SECTIONS));
        }
    }
}
