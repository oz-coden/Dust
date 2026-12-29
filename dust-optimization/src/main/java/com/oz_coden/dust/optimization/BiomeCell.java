package com.oz_coden.dust.optimization;

/**
 * Squared distances from a 4x4x4 grid to eight displaced corners.
 * Supply every corner before querying. Each worker owns its scratch space.
 */
public final class BiomeCell {
    private final double[] xs = new double[32];
    private final double[] ys = new double[32];
    private final double[] zs = new double[32];
    private final int[] keys = new int[8];

    /** The three low bits of the corner select the high X, Y and Z sides, respectively. */
    public void corner(int corner, int key, double dx, double dy, double dz) {
        keys[corner] = key;
        axis(xs, corner, corner >> 2, dx);
        axis(ys, corner, (corner >> 1) & 1, dy);
        axis(zs, corner, corner & 1, dz);
    }

    private static void axis(double[] costs, int corner, int side, double displacement) {
        for (int i = 0; i < 4; i++) {
            double delta = (i * 0.25 - side) + displacement;
            costs[i * 8 + corner] = delta * delta;
        }
    }

    /** Coordinates within the cell, each in [0, 3]. Preserve sum order and the first winner on ties. */
    public int nearest(int x, int y, int z) {
        int ix = x * 8;
        int iy = y * 8;
        int iz = z * 8;
        int best = 0;
        double distance = xs[ix] + ys[iy] + zs[iz];
        for (int c = 1; c < 8; c++) {
            double next = xs[ix + c] + ys[iy + c] + zs[iz + c];
            if (next < distance) {
                distance = next;
                best = c;
            }
        }
        return keys[best];
    }
}
