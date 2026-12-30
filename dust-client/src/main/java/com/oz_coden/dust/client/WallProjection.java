package com.oz_coden.dust.client;

/** Batch 6 only. World coordinates expressed in the fixture's right/up/forward basis. */
public final class WallProjection {
    public static final int WIDTH = 10;
    public static final int HEIGHT = 6;
    public static final int CELLS = WIDTH * HEIGHT;
    public static final int DEPTH = 5;
    public static final int HALF_WIDTH = 4;
    public static final int HALF_HEIGHT = 3;

    private WallProjection() {}

    // Project a padded unit cell including its label and backing chest. For each
    // axis the perspective extrema occur at the near or far depth of the box.
    public static boolean covered(int index, double eyeX, double eyeY, double eyeZ, boolean half) {
        if (index < 0 || index >= CELLS || !(eyeZ < DEPTH)) return false;
        double near = (DEPTH - eyeZ) / (9 - eyeZ);
        double far = (DEPTH - eyeZ) / (12 - eyeZ);
        double x = index % WIDTH - 4.5;
        double y = index / WIDTH - 2.5;
        double right = half ? 0 : HALF_WIDTH;
        return inside(x, eyeX, near, -HALF_WIDTH, right) && inside(x, eyeX, far, -HALF_WIDTH, right)
                && inside(y, eyeY, near, -HALF_HEIGHT, HALF_HEIGHT)
                && inside(y, eyeY, far, -HALF_HEIGHT, HALF_HEIGHT);
    }

    private static boolean inside(double center, double eye, double fraction, double min, double max) {
        double middle = eye + (center - eye) * fraction;
        double radius = 0.55 * fraction;
        return middle - radius > min && middle + radius < max;
    }
}
