package com.oz_coden.dust.benchmark;

import com.oz_coden.dust.optimization.BiomeCell;
import java.util.Random;

final class BiomeCellChecks {
    private BiomeCellChecks() {}

    static void run() {
        var cell = new BiomeCell();
        var random = new Random(92763);
        var offsets = new double[8][3];
        for (int trial = 0; trial < 4096; trial++) {
            // The zero grid has exact ties. Include both quantized and near-tie displacements.
            for (int c = 0; c < 8; c++) {
                for (int axis = 0; axis < 3; axis++) {
                    offsets[c][axis] = switch (trial % 4) {
                        case 0 -> trial == 0 ? 0.0 : Math.scalb(random.nextInt(-4, 5), -54);
                        case 1 -> (random.nextInt(1024) / 1024.0 - 0.5) * 0.9;
                        case 2 -> (random.nextInt(7) - 3) * 0.125;
                        default -> random.nextDouble(-0.45, 0.45);
                    };
                }
                cell.corner(c, trial - 13 * c, offsets[c][0], offsets[c][1], offsets[c][2]);
            }
            for (int i = 0; i < 64; i++) {
                int x = i / 16;
                int y = (i / 4) % 4;
                int z = i % 4;
                int winner = reference(offsets, x, y, z);
                if (cell.nearest(x, y, z) != trial - 13 * winner) {
                    throw new AssertionError("Corner mismatch at trial " + trial + ", point " + i);
                }
            }
        }
    }

    private static int reference(double[][] offsets, int x, int y, int z) {
        int winner = -1;
        double best = Double.POSITIVE_INFINITY;
        for (int c = 0; c < 8; c++) {
            double dx = x / 4.0 - (c >= 4 ? 1 : 0) + offsets[c][0];
            double dy = y / 4.0 - (c % 4 >= 2 ? 1 : 0) + offsets[c][1];
            double dz = z / 4.0 - (c % 2) + offsets[c][2];
            double distance = dx * dx + dy * dy + dz * dz;
            if (distance < best) {
                best = distance;
                winner = c;
            }
        }
        return winner;
    }
}
