package com.oz_coden.dust.fabric;

import com.oz_coden.dust.optimization.BiomeCell;
import com.oz_coden.dust.server.ServerFeature.Mode;
import com.oz_coden.dust.server.VerificationSession;
import java.util.concurrent.atomic.LongAdder;
import net.minecraft.core.Holder;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.biome.CachedChunkBiomeResolver;
import net.minecraft.world.level.chunk.PalettedContainer;

/** A cell captures one session. Old workers cannot publish into a new report. */
public final class BiomeUpscale extends VerificationSession {
    private static final ThreadLocal<Scratch> LOCAL = ThreadLocal.withInitial(Scratch::new);
    private static volatile BiomeUpscale current = new BiomeUpscale(Mode.OFF);
    private final LongAdder cells = new LongAdder();
    private final LongAdder blocks = new LongAdder();

    private BiomeUpscale(Mode mode) {
        super(mode);
    }

    private static final class Scratch {
        final BiomeCell cell = new BiomeCell();
        boolean busy;
    }

    public static BiomeUpscale active() {
        BiomeUpscale session = current;
        return session.effectiveMode() == Mode.OFF ? null : session;
    }

    /** Fall back to the original fill on re-entry, including calls made by another mod. */
    public BiomeCell acquire() {
        Scratch scratch = LOCAL.get();
        if (scratch.busy) return null;
        scratch.busy = true;
        return scratch.cell;
    }

    public void release() {
        LOCAL.get().busy = false;
    }

    /** Return true to run the original fill. Verification never touches the destination. */
    public boolean useOriginal(BiomeCell cell, CachedChunkBiomeResolver resolver, Holder<Biome>[] biomes,
                               PalettedContainer<Holder<Biome>> target, int baseX, int baseY, int baseZ,
                               int x0, int y0, int z0, int x1, int y1, int z1) {
        if (failed()) return true;
        boolean verify = verifying();
        int fx = (baseX - 2) & 3;
        int fy = (baseY - 2) & 3;
        int fz = (baseZ - 2) & 3;
        // Maintain palette insertion order, including at section edges.
        for (int x = x0; x <= x1; x++) {
            for (int z = z0; z <= z1; z++) {
                for (int y = y0; y <= y1; y++) {
                    var result = biomes[cell.nearest((fx + x) & 3, (fy + y) & 3, (fz + z) & 3)];
                    if (verify) {
                        if (result != resolver.getBiome(baseX + x, baseY + y, baseZ + z)) {
                            mismatch();
                            return true;
                        }
                    } else {
                        target.setUnchecked(x, y, z, result);
                    }
                }
            }
        }
        cells.increment();
        blocks.add((long) (x1 - x0 + 1) * (y1 - y0 + 1) * (z1 - z0 + 1));
        return verify;
    }

    static void start(Mode mode) { current = new BiomeUpscale(mode); }
    static void clear() { start(current.effectiveMode()); }
    static String modeName() { return current.stateName(); }

    static String counters() {
        var session = current;
        return "cells=" + session.cells.sum() + " blocks=" + session.blocks.sum()
                + " mismatches=" + session.mismatches();
    }
}
