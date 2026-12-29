package com.oz_coden.dust.fabric;

import com.google.common.collect.Comparators;
import com.oz_coden.dust.optimization.CandidateFilter;
import com.sun.management.ThreadMXBean;
import it.unimi.dsi.fastutil.longs.LongOpenHashSet;
import java.lang.management.ManagementFactory;
import java.util.Arrays;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.Random;
import java.util.Set;
import java.util.Spliterator;
import net.minecraft.world.level.ChunkPos;

/** Runs on the game's dependency versions, outside the server tick loop. */
public final class SelectionChecks {
    private static final int[] QUOTAS = {1, 2, 3, 4, 5, 6, 7, 8, 9, 10, 32, 64};
    private static volatile List<Long> result;

    private SelectionChecks() {}

    private record Workload(ChunkPos center, Set<Long> keys) {
        List<Long> select(int quota, boolean filter) {
            var least = Comparators.least(quota, Comparator.comparingInt((Long p) -> center.distanceSquared(p)));
            var stream = keys.stream();
            if (!filter) return stream.collect(least);
            return CandidateFilter.collect((Spliterator.OfLong) stream.spliterator(), quota, center::distanceSquared, least);
        }
    }

    private static Workload workload(Random random, int size, int shape, boolean extremes) {
        var center = extremes ? new ChunkPos(random.nextInt(), random.nextInt())
                : new ChunkPos(random.nextInt(-10000, 10001), random.nextInt(-10000, 10001));
        if (shape == 0) center = new ChunkPos(0, 0);
        var keys = new LongOpenHashSet();
        int radiusSquared = Math.max(64, size);
        int span = (int) Math.ceil(Math.sqrt(2.0 * radiusSquared));
        if (shape == 4) span *= 2;
        if (extremes && size > 0) keys.add(0L);
        while (keys.size() < size) {
            int x = random.nextInt(span) - span / 2;
            int z = random.nextInt(span) - span / 2;
            int d = x * x + z * z;
            if (shape == 4 && (d < radiusSquared || d > 1.6 * radiusSquared)) continue;
            long key = switch (shape) {
                case 0, 1, 4 -> new ChunkPos(center.x() + x, center.z() + z).pack();
                case 2 -> new ChunkPos(center.x() + 32, center.z() + keys.size() - size / 2).pack();
                case 3 -> random.nextLong(); // Include signed overflow in the game's distance function.
                default -> throw new AssertionError();
            };
            keys.add(key);
        }
        return new Workload(center, keys);
    }

    public static void main(String[] args) {
        if (CandidateFilter.eligible(127, 1) || !CandidateFilter.eligible(128, 1)
                || CandidateFilter.eligible(287, 9) || !CandidateFilter.eligible(288, 9)
                || CandidateFilter.eligible(4096, 0) || CandidateFilter.eligible(4096, 10)) {
            throw new AssertionError("Unexpected selection boundary");
        }
        var random = new Random(0x5e1ec7);
        int count = 0;
        int[] boundaries = {0, 1, 2, 8, 9, 10, 17, 18, 19, 63, 64, 65, 127, 128, 129, 287, 288, 289, 1024, 4096};
        for (int shape = 0; shape < 5; shape++) {
            for (int i = 0; i < 512; i++) {
                int size = i < boundaries.length ? boundaries[i] : random.nextInt(1, 1537);
                var work = workload(random, size, shape, true);
                for (int quota : QUOTAS) {
                    var expected = work.select(quota, false);
                    var actual = work.select(quota, true);
                    if (!actual.equals(expected) || work.keys.size() != size) {
                        throw new AssertionError("shape=" + shape + " iteration=" + i + " size=" + size
                                + " quota=" + quota + " expected=" + expected + " got=" + actual);
                    }
                    count++;
                }
            }
        }
        System.out.println("Selection checks passed, ordered comparisons=" + count);
        if (Arrays.asList(args).contains("measure")) measure();
    }

    private static void measure() {
        if (!(ManagementFactory.getThreadMXBean() instanceof ThreadMXBean bean)
                || !bean.isThreadCpuTimeEnabled() || !bean.isThreadAllocatedMemoryEnabled()) {
            throw new IllegalStateException("Thread CPU time and allocation counters required");
        }
        var random = new Random(20261229);
        var warmup = workload(random, 512, 1, false);
        for (int i = 0; i < 10_000; i++) result = warmup.select(9, (i & 1) == 0);
        System.out.println("shape size quota eligible baselineCPU(ns) filterCPU(ns) baselineB filterB");
        for (int shape : new int[]{1, 2, 4}) {
            for (int size : new int[]{64, 128, 288, 1024, 4096}) {
                var inputs = new Workload[8];
                Arrays.setAll(inputs, index -> workload(random, size, shape, false));
                for (int quota : new int[]{1, 9, 32, 64}) {
                    if (quota >= size) continue;
                    for (var work : inputs) {
                        if (!work.select(quota, false).equals(work.select(quota, true))) {
                            throw new AssertionError("Mismatched benchmark input");
                        }
                    }
                    int reps = Math.max(32, 65536 / size);
                    long[][] time = new long[2][9];
                    long[][] bytes = new long[2][9];
                    for (int i = 0; i < 9; i++) {
                        for (int j = 0; j < 2; j++) {
                            int path = (i + j) % 2;
                            long before = bean.getCurrentThreadAllocatedBytes();
                            long start = bean.getCurrentThreadCpuTime();
                            for (int r = 0; r < reps; r++) {
                                result = inputs[r % inputs.length].select(quota, path == 1);
                            }
                            time[path][i] = (bean.getCurrentThreadCpuTime() - start) / reps;
                            bytes[path][i] = (bean.getCurrentThreadAllocatedBytes() - before) / reps;
                        }
                    }
                    System.out.printf(Locale.ROOT, "%d %d %d %b %d %d %d %d%n", shape, size, quota,
                            CandidateFilter.eligible(size, quota), median(time[0]), median(time[1]),
                            median(bytes[0]), median(bytes[1]));
                }
            }
        }
    }

    private static long median(long[] values) {
        Arrays.sort(values);
        return values[values.length / 2];
    }
}
