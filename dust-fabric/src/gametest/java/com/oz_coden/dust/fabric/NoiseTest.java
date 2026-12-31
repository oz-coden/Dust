package com.oz_coden.dust.fabric;

import java.lang.management.ManagementFactory;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.function.Supplier;
import java.util.function.UnaryOperator;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.levelgen.densityfunction.DensityBuffer;
import net.minecraft.world.level.levelgen.densityfunction.DensityVolume;
import net.minecraft.world.level.levelgen.synth.PerlinNoise;
import net.minecraft.world.level.levelgen.synth.SmearedPerlinNoise;

/** Exercise the transformed methods, including the accumulator from earlier layers. */
@SuppressWarnings("deprecation")
public final class NoiseTest {
    private static final int POINTS = 5 * 49 * 5;
    private static volatile Capture pending;

    private record Capture(ChunkPos center, List<Sample> samples) {}

    record Sample(PerlinNoise noise, DensityVolume volume, double horizontal, double vertical,
                  float amplitude, float[] input) {
        void run(DensityBuffer target) {
            noise.addToVolume(target, volume, horizontal, vertical, amplitude);
        }
    }

    private NoiseTest() {}

    public static void capture(PerlinNoise noise, DensityBuffer buffer, DensityVolume volume,
                               double horizontal, double vertical, float amplitude) {
        var request = pending;
        if (request == null || volume.sizeX() != 5 || volume.sizeY() != 49 || volume.sizeZ() != 5
                || request.center.x() * 16 != volume.minBlockX() || request.center.z() * 16 != volume.minBlockZ()) {
            return;
        }
        synchronized (request) {
            if (request != pending) return;
            request.samples.add(new Sample(noise, volume, horizontal, vertical, amplitude,
                    Arrays.copyOf(buffer.asArrayUnsafe(), POINTS)));
        }
    }

    static <T> T sample(ChunkPos center, List<Sample> samples, Supplier<T> generate) {
        var request = new Capture(center, samples);
        int before = samples.size();
        pending = request;
        try {
            var result = generate.get();
            synchronized (request) {
                if (samples.size() == before) throw new AssertionError("Missing noise inputs at " + center);
            }
            return result;
        } finally {
            synchronized (request) {
                pending = null;
            }
        }
    }

    static void check(GameTestHelper test, UnaryOperator<String> command) {
        var random = RandomSource.create(9801);
        var plain = new PerlinNoise(random);
        var smeared = new SmearedPerlinNoise(random, 0.017);
        var volume = new DensityVolume(5, 49, 5, -29_999_984, -64, 29_999_952, 4, 8, 4);
        var initial = new float[POINTS];
        for (int i = 0; i < POINTS; i++) initial[i] = i % 2 == 0 ? -0.0f : random.nextFloat() - 0.5f;
        try {
            for (var noise : List.of(plain, smeared)) {
                for (double vertical : new double[]{0.00001, 0.03, 0.0625}) {
                    var sample = new Sample(noise, volume, 42.77575, vertical, -0.7f, initial);
                    var reference = evaluate(command, sample, "off");
                    for (var mode : List.of("verify", "on")) {
                        compare(reference, evaluate(command, sample, mode));
                        var report = command.apply("noise");
                        test.assertTrue(report.equals(expected(mode, noise == plain ? 1 : 0, noise == plain ? 0 : 1)), report);
                    }
                }
            }
            var flat = new DensityVolume(5, 1, 5, 0, -64, 0, 4, 8, 4);
            for (var sample : List.of(new Sample(plain, volume, 1, Math.nextUp(0.0625), 1, initial),
                    new Sample(smeared, flat, 1, 0.01, 1, initial),
                    new Sample(new PerlinNoise(random) {}, volume, 1, 0.01, 1, initial))) {
                compare(evaluate(command, sample, "off"), evaluate(command, sample, "on"));
                test.assertTrue(command.apply("noise").equals(expected("on", 0, 0)), "Unexpected interception");
            }
            command.apply("noise verify");
            var session = TerrainNoise.active();
            command.apply("reset");
            checkMismatch(test, session, plain, volume);
            test.assertTrue(command.apply("noise").equals(expected("verify", 0, 0)), "Stale session leaked");
            checkMismatch(test, TerrainNoise.active(), plain, volume);
            test.assertTrue(TerrainNoise.active() == null
                    && command.apply("noise").equals("Dust | noise failed | plain=1 smeared=0 mismatches=1"),
                    "Signed-zero mismatch did not disable verification");
            command.apply("reset");
            test.assertTrue(command.apply("noise").equals(expected("off", 0, 0)), "Reset reactivated noise");
        } finally {
            command.apply("noise off");
        }
    }

    // Zero amplitude makes the candidate +0 everywhere, independent of the gradients.
    // A nested vanilla call must bypass the busy workspace. Only the last sign bit differs.
    private static void checkMismatch(GameTestHelper test, TerrainNoise session, PerlinNoise noise,
                                      DensityVolume volume) {
        var buffer = DensityBuffer.createUnpooled(POINTS);
        boolean handled = session.fill(noise, new byte[256], 0, 0, 0, buffer, volume, 1, 0.01, 0, args -> {
            var original = (DensityBuffer) args[0];
            noise.addToVolume(original, volume, 1, 0.01, 0);
            original.asArrayUnsafe()[POINTS - 1] = -0.0f;
            return null;
        });
        test.assertTrue(handled && Float.floatToRawIntBits(buffer.asArrayUnsafe()[POINTS - 1]) == Integer.MIN_VALUE,
                "Verification overwrote the original result");
    }

    private static DensityBuffer evaluate(UnaryOperator<String> command, Sample sample, String mode) {
        command.apply("noise " + mode);
        var buffer = DensityBuffer.createUnpooled(sample.volume.size());
        System.arraycopy(sample.input, 0, buffer.asArrayUnsafe(), 0, buffer.size());
        sample.run(buffer);
        return buffer;
    }

    private static void compare(DensityBuffer a, DensityBuffer b) {
        for (int i = 0; i < a.size(); i++) {
            if (Float.floatToRawIntBits(a.asArrayUnsafe()[i]) != Float.floatToRawIntBits(b.asArrayUnsafe()[i])) {
                throw new AssertionError("Noise accumulator differs at index " + i);
            }
        }
    }

    private static String expected(String mode, int plain, int smeared) {
        return "Dust | noise " + mode + " | plain=" + plain + " smeared=" + smeared + " mismatches=0";
    }

    /** Time every captured 5 x 49 x 5 layer, including calls delegated in both modes. */
    static void replay(UnaryOperator<String> command, List<Sample> samples) {
        var clock = ManagementFactory.getThreadMXBean();
        boolean cpu = clock.isCurrentThreadCpuTimeSupported() && clock.isThreadCpuTimeEnabled();
        int count = samples.size();
        int plain = 0;
        int smeared = 0;
        var a = new DensityBuffer[count];
        var b = new DensityBuffer[count];
        for (int i = 0; i < count; i++) {
            var sample = samples.get(i);
            a[i] = DensityBuffer.createUnpooled(POINTS);
            b[i] = DensityBuffer.createUnpooled(POINTS);
            if (TerrainNoise.supported(sample.volume, sample.horizontal, sample.vertical, sample.amplitude)) {
                if (sample.noise instanceof SmearedPerlinNoise) smeared++;
                else plain++;
            }
        }
        if (plain == 0 || smeared == 0 || plain + smeared == count) {
            throw new AssertionError("Missing optimized or delegated noise layers");
        }
        for (int pair = -6; pair < 8; pair++) {
            for (int pass = 0; pass < 2; pass++) {
                boolean on = ((pair + pass) & 1) != 0;
                var mode = on ? "on" : "off";
                var buffers = pass == 0 ? a : b;
                command.apply("noise " + mode);
                for (int i = 0; i < count; i++) {
                    System.arraycopy(samples.get(i).input, 0, buffers[i].asArrayUnsafe(), 0, POINTS);
                }
                long start = cpu ? clock.getCurrentThreadCpuTime() : System.nanoTime();
                for (int i = 0; i < count; i++) samples.get(i).run(buffers[i]);
                long elapsed = (cpu ? clock.getCurrentThreadCpuTime() : System.nanoTime()) - start;
                var report = command.apply("noise");
                if (!report.equals(expected(mode, on ? plain : 0, on ? smeared : 0))) throw new AssertionError(report);
                if (pair >= 0) {
                    System.out.println("GameTest noise pair=" + pair + " cpu=" + cpu + " layers=" + count
                            + " ns=" + elapsed + " " + report);
                }
            }
            for (int i = 0; i < count; i++) compare(a[i], b[i]);
        }
    }
}
