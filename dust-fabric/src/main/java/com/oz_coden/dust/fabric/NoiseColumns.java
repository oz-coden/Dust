package com.oz_coden.dust.fabric;

import com.oz_coden.dust.fabric.mixin.SmearAccess;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.levelgen.densityfunction.DensityVolume;
import net.minecraft.world.level.levelgen.synth.GradientNoise;

/** Access the game's protected gradient table and coordinate wrapping without copying either. */
abstract class NoiseColumns extends GradientNoise {
    private NoiseColumns(RandomSource random) {
        super(random);
    }

    static final int WIDTH = 5;
    static final int HEIGHT = 49;
    static final int POINTS = WIDTH * WIDTH * HEIGHT;

    static final class Plan {
        final int[] lattice = new int[HEIGHT];
        final float[] fade = new float[HEIGHT];
        final float[] delta = new float[HEIGHT];
        final int[] end = new int[HEIGHT];

        // Each consecutive run uses the same eight gradients throughout a column.
        void prepare(DensityVolume volume, double scale, double offset, SmearAccess smear) {
            int run = 0;
            for (int i = 0; i < HEIGHT; i++) {
                double raw = volume.blockY(i) * scale;
                double position = wrap(raw) + offset;
                int cell = Mth.floor(position);
                double fraction = position - cell;
                fade[i] = Mth.smoothstep((float) fraction);
                delta[i] = (float) (smear == null ? fraction : fraction - smear.dust$adjustment(raw, fraction));
                if (i == 0 || lattice[run] != cell) {
                    run = i;
                    lattice[run] = cell;
                }
                end[run] = i + 1;
            }
        }
    }

    private static int permute(byte[] table, int index) {
        return table[index & 255] & 255;
    }

    private static Gradient gradient(byte[] table, int index) {
        return GRADIENT[permute(table, index) & 15];
    }

    static void accumulate(Plan plan, float[] result, DensityVolume volume, double horizontal, float amplitude,
                           byte[] table, double offsetX, double offsetZ) {
        int start = 0;
        for (int x = 0; x < WIDTH; x++) {
            double px = wrap(volume.blockX(x) * horizontal) + offsetX;
            int ix = Mth.floor(px);
            float dx = (float) (px - ix);
            int left = permute(table, ix);
            int right = permute(table, ix + 1);
            for (int z = 0; z < WIDTH; z++) {
                double pz = wrap(volume.blockZ(z) * horizontal) + offsetZ;
                int iz = Mth.floor(pz);
                float dz = (float) (pz - iz);
                column(plan, result, start, amplitude, table, left, right, iz, dx, dz);
                start += HEIGHT;
            }
        }
    }

    private static void column(Plan plan, float[] result, int start, float amplitude, byte[] table,
                               int left, int right, int iz, float dx, float dz) {
        float tx = Mth.smoothstep(dx);
        float tz = Mth.smoothstep(dz);
        for (int first = 0, end; first < HEIGHT; first = end) {
            end = plan.end[first];
            int y = plan.lattice[first];
            int a = permute(table, left + y) + iz;
            int b = permute(table, right + y) + iz;
            int c = permute(table, left + y + 1) + iz;
            int d = permute(table, right + y + 1) + iz;
            Gradient g0 = gradient(table, a), g1 = gradient(table, b);
            Gradient g2 = gradient(table, c), g3 = gradient(table, d);
            Gradient g4 = gradient(table, a + 1), g5 = gradient(table, b + 1);
            Gradient g6 = gradient(table, c + 1), g7 = gradient(table, d + 1);
            float p0 = g0.dotXz(dx, dz), p1 = g1.dotXz(dx - 1, dz);
            float p2 = g2.dotXz(dx, dz), p3 = g3.dotXz(dx - 1, dz);
            float p4 = g4.dotXz(dx, dz - 1), p5 = g5.dotXz(dx - 1, dz - 1);
            float p6 = g6.dotXz(dx, dz - 1), p7 = g7.dotXz(dx - 1, dz - 1);
            for (int i = first; i < end; i++) {
                float dy = plan.delta[i];
                float upper = dy - 1;
                result[start + i] += amplitude * Mth.lerp3(tx, plan.fade[i], tz,
                        p0 + g0.y() * dy, p1 + g1.y() * dy, p2 + g2.y() * upper, p3 + g3.y() * upper,
                        p4 + g4.y() * dy, p5 + g5.y() * dy, p6 + g6.y() * upper, p7 + g7.y() * upper);
            }
        }
    }
}
