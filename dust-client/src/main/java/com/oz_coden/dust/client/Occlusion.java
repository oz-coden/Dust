package com.oz_coden.dust.client;

import java.util.Arrays;

/**
 * Conservative test for an axis-aligned cube. A single fully covered cross-section
 * between eye and target proves occlusion. Diagonal or incomplete walls may miss.
 * One instance per view. The grid must stay fixed until the next begin().
 */
public final class Occlusion {
    @FunctionalInterface
    public interface Grid {
        boolean opaque(int x, int y, int z);
    }

    private static final int SIZE = 4096;
    private static final int MASK = SIZE - 1;
    private static final int MAX_READS = 4096;
    private final int[] stamps = new int[SIZE];
    private final int[] xs = new int[SIZE], ys = new int[SIZE], zs = new int[SIZE];
    private final boolean[] solids = new boolean[SIZE];
    // A hint selects a plane to try first. Neither collisions nor stale hints can hide a target.
    private final int[] hints = new int[SIZE];
    private double eyeX, eyeY, eyeZ;
    private boolean cached;
    private int epoch, reads, hits, reused, tested, hidden;

    // A negative result is safe to reuse only as a decision to draw more.
    private int emptyViews, wait, groupHits;
    private boolean automatic, grouping, sleeping;
    private Groups groups;
    private boolean planes;
    private int planeAxis, planeSlice, left, right, bottom, top;

    private static final class Groups {
        final int[] seen = new int[256], x = new int[256], y = new int[256], z = new int[256];
        final boolean[] result = new boolean[256];
    }

    public int groupHits() { return groupHits; }
    public boolean sleeping() { return sleeping; }

    public int reads() { return reads; }
    public int hits() { return hits; }
    public int reused() { return reused; }
    public int tested() { return tested; }
    public int hidden() { return hidden; }

    public void begin(double x, double y, double z, boolean cache) {
        begin(x, y, z, cache, false);
    }

    /** After three unproductive views, check once per 16 views until a hit or camera movement. */
    public void begin(double x, double y, double z, boolean cache, boolean adaptive) {
        begin(x, y, z, cache, adaptive, adaptive);
    }

    public void begin(double x, double y, double z, boolean cache, boolean adaptive, boolean group) {
        begin(x, y, z, cache, adaptive, group, false);
    }

    /** Compare the old padded-cell test with reuse of proven rectangles in exactly this view. */
    public void begin(double x, double y, double z, boolean cache, boolean adaptive, boolean group, boolean rectangles) {
        planes = rectangles;
        planeAxis = -1;
        grouping = group;
        if (!adaptive || !automatic || x != eyeX || y != eyeY || z != eyeZ || hidden != 0) {
            emptyViews = wait = 0;
        } else if (!sleeping && tested > 0 && ++emptyViews >= 3) {
            emptyViews = 3;
            wait = 15;
        }
        automatic = adaptive;
        sleeping = wait > 0;
        if (sleeping) wait--;
        groupHits = 0;
        if (++epoch == 0) {
            if (groups != null) Arrays.fill(groups.seen, 0);
            Arrays.fill(stamps, 0);
            epoch = 1;
        }
        eyeX = x;
        eyeY = y;
        eyeZ = z;
        cached = cache;
        reads = hits = reused = tested = hidden = 0;
    }

    public boolean covered(Grid grid, double x, double y, double z, double radius) {
        tested++;
        if (sleeping || !(radius >= 0.5 && radius <= 2) || reads >= MAX_READS) return false;
        double dx = Math.abs(x - eyeX), dy = Math.abs(y - eyeY), dz = Math.abs(z - eyeZ);
        double distance = Math.max(dx, Math.max(dy, dz));
        if (!(distance >= 4 && distance <= 32)) return false;
        int slot = hash(floor(x), floor(y), floor(z));
        // Each two-block cell fits in a cube of radius two including the target's padding.
        // A failed group proof falls back to individual tests, never to a hidden result.
        if (grouping && radius <= 1 && group(grid, floor(x) | 1, floor(y) | 1, floor(z) | 1)) {
            hidden++;
            return true;
        }
        boolean blocked;
        if (distance == dx) {
            blocked = scan(grid, slot, 0, eyeX, eyeY, eyeZ, x, y, z, radius);
        } else if (distance == dy) {
            blocked = scan(grid, slot, 1, eyeY, eyeZ, eyeX, y, z, x, radius);
        } else {
            blocked = scan(grid, slot, 2, eyeZ, eyeX, eyeY, z, x, y, radius);
        }
        if (blocked) hidden++;
        return blocked;
    }

    private boolean group(Grid grid, int x, int y, int z) {
        if (groups == null) groups = new Groups();
        Groups g = groups;
        int slot = hash(x >> 1, y >> 1, z >> 1);
        int i = slot & 255;
        if (g.seen[i] == epoch && g.x[i] == x && g.y[i] == y && g.z[i] == z) {
            if (g.result[i]) groupHits++;
            return g.result[i];
        }
        g.x[i] = x;
        g.y[i] = y;
        g.z[i] = z;
        g.seen[i] = epoch;
        double dx = Math.abs(x - eyeX), dy = Math.abs(y - eyeY), dz = Math.abs(z - eyeZ);
        double distance = Math.max(dx, Math.max(dy, dz));
        boolean blocked = false;
        if (distance >= 5 && distance <= 32) {
            if (distance == dx) blocked = scan(grid, slot, 0, eyeX, eyeY, eyeZ, x, y, z, 2);
            else if (distance == dy) blocked = scan(grid, slot, 1, eyeY, eyeZ, eyeX, y, z, x, 2);
            else blocked = scan(grid, slot, 2, eyeZ, eyeX, eyeY, z, x, y, 2);
        }
        return g.result[i] = blocked;
    }

    private boolean scan(Grid grid, int slot, int axis, double eye, double u, double v,
                         double target, double x, double y, double radius) {
        int sign = target > eye ? 1 : -1;
        double distance = Math.abs(target - eye);
        int first = floor(eye) + sign * 2;
        int count = Math.min(16, (int) Math.ceil(distance - radius - Math.abs(first + 0.5 - eye)));
        int hint = cached ? hints[slot] - 1 : -1;
        if (hint >= count) hint = -1;
        for (int i = 0; i < count && reads < MAX_READS; i++) {
            int step = hint < 0 ? i : i == 0 ? hint : i <= hint ? i - 1 : i;
            int slice = first + sign * step;
            double d = (slice + 0.5 - eye) * sign;
            if (d <= 0 || d >= distance - radius) continue;
            double near = d / (distance - radius), far = d / (distance + radius);
            // The min and max come from near/far corners. Include both tiles on a seam.
            int minX = lower(u, x - radius, near, far);
            int maxX = upper(u, x + radius, near, far);
            int minY = lower(v, y - radius, near, far);
            int maxY = upper(v, y + radius, near, far);
            if (maxX - minX > 5 || maxY - minY > 5) continue;
            if (planes && planeAxis == axis && planeSlice == slice
                    && left <= minX && right >= maxX && bottom <= minY && top >= maxY) {
                groupHits++;
                if (cached) hints[slot] = step + 1;
                return true;
            }
            if (filled(grid, axis, slice, minX, maxX, minY, maxY)) {
                if (planes) remember(axis, slice, minX, maxX, minY, maxY);
                if (cached) hints[slot] = step + 1;
                if (step == hint) reused++;
                return true;
            }
        }
        if (cached) hints[slot] = 0;
        return false;
    }

    // Combine only adjacent/overlapping rectangles with one identical span.
    // A bounding box around an L-shape could incorrectly hide a visible object.
    private void remember(int axis, int slice, int x0, int x1, int y0, int y1) {
        if (planeAxis == axis && planeSlice == slice) {
            if (bottom == y0 && top == y1 && x0 <= right + 1 && x1 >= left - 1) {
                left = Math.min(left, x0);
                right = Math.max(right, x1);
                return;
            }
            if (left == x0 && right == x1 && y0 <= top + 1 && y1 >= bottom - 1) {
                bottom = Math.min(bottom, y0);
                top = Math.max(top, y1);
                return;
            }
        }
        planeAxis = axis;
        planeSlice = slice;
        left = x0;
        right = x1;
        bottom = y0;
        top = y1;
    }

    private static int lower(double eye, double edge, double near, double far) {
        return floor(eye + (edge - eye) * (edge < eye ? near : far) - 0.00001);
    }

    private static int upper(double eye, double edge, double near, double far) {
        return floor(eye + (edge - eye) * (edge > eye ? near : far) + 0.00001);
    }

    private boolean filled(Grid grid, int axis, int slice, int minX, int maxX, int minY, int maxY) {
        for (int x = minX; x <= maxX; x++) {
            for (int y = minY; y <= maxY; y++) {
                boolean solid = switch (axis) {
                    case 0 -> solid(grid, slice, x, y);
                    case 1 -> solid(grid, y, slice, x);
                    default -> solid(grid, x, y, slice);
                };
                if (!solid) return false;
            }
        }
        return true;
    }

    private static int floor(double value) { return (int) Math.floor(value); }

    private static int hash(int x, int y, int z) {
        return (x * 73856093 ^ y * 19349663 ^ z * 83492791) & MASK;
    }

    private boolean solid(Grid grid, int x, int y, int z) {
        int index = hash(x, y, z);
        if (cached && stamps[index] == epoch && xs[index] == x && ys[index] == y && zs[index] == z) {
            hits++;
            return solids[index];
        }
        if (reads >= MAX_READS) return false;
        reads++;
        boolean opaque = grid.opaque(x, y, z);
        if (cached) {
            stamps[index] = epoch;
            xs[index] = x;
            ys[index] = y;
            zs[index] = z;
            solids[index] = opaque;
        }
        return opaque;
    }
}
