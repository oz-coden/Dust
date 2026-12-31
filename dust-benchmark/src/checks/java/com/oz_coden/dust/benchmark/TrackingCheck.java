package com.oz_coden.dust.benchmark;

import java.util.BitSet;
import java.util.HashMap;
import java.util.Map;

/** Candidate counts for a synthetic horizontal view. No change to Minecraft's tracking policy. */
final class TrackingCheck {
    private static final int PLAYERS = 100;
    private static final int SIDE = 64;
    private static final int RADIUS = 64;

    private TrackingCheck() {}

    private static long key(int x, int z) { return ((long) x << 32) | (z & 0xffffffffL); }

    static void run() {
        var seen = new BitSet[10000];
        for (int round = 0; round < 3; round++) {
            int[] px = new int[PLAYERS], pz = new int[PLAYERS];
            Map<Long, BitSet> buckets = new HashMap<>();
            for (int i = 0; i < PLAYERS; i++) {
                px[i] = round == 2 ? 0 : (i % 10 - 5) * SIDE + (round == 1 && i % 4 == 0 ? 257 : 0);
                pz[i] = round == 2 ? 0 : (i / 10 - 5) * SIDE;
                long cell = key(Math.floorDiv(px[i], SIDE), Math.floorDiv(pz[i], SIDE));
                buckets.computeIfAbsent(cell, ignored -> new BitSet()).set(i);
            }
            int visits = 0, matches = 0;
            for (int e = 0; e < seen.length; e++) {
                int x = round == 2 ? e % 10 : (e % 100 - 50) * 6;
                int z = round == 2 ? 0 : (e / 100 - 50) * 6;
                var candidates = new BitSet();
                for (int cx = Math.floorDiv(x - RADIUS, SIDE); cx <= Math.floorDiv(x + RADIUS, SIDE); cx++) {
                    for (int cz = Math.floorDiv(z - RADIUS, SIDE); cz <= Math.floorDiv(z + RADIUS, SIDE); cz++) {
                        var nearby = buckets.get(key(cx, cz));
                        if (nearby != null) candidates.or(nearby);
                    }
                }
                // Include old viewers so a teleport cannot strand an entity on the client.
                if (seen[e] != null) candidates.or(seen[e]);
                visits += candidates.cardinality();
                var exact = new BitSet();
                for (int i = 0; i < PLAYERS; i++) {
                    int dx = x - px[i], dz = z - pz[i];
                    if (dx * dx + dz * dz <= RADIUS * RADIUS) exact.set(i);
                }
                var needed = (BitSet) exact.clone();
                if (seen[e] != null) needed.or(seen[e]);
                needed.andNot(candidates);
                if (!needed.isEmpty()) throw new AssertionError("Missing viewer transition");
                seen[e] = exact;
                matches += exact.cardinality();
            }
            if (round == 2 ? visits != PLAYERS * seen.length : visits >= PLAYERS * seen.length) {
                throw new AssertionError("Invalid spatial fixture");
            }
            System.out.println("Tracking model round=" + round + " candidates=" + visits + " pairs=" + matches);
        }
    }
}
