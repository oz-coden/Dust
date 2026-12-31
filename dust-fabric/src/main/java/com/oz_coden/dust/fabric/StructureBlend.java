package com.oz_coden.dust.fabric;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.oz_coden.dust.server.ServerFeature.Mode;
import com.oz_coden.dust.server.VerificationSession;
import java.util.List;
import java.util.concurrent.atomic.LongAdder;
import net.minecraft.world.level.levelgen.Beardifier;
import net.minecraft.world.level.levelgen.densityfunction.DensityBuffer;
import net.minecraft.world.level.levelgen.densityfunction.DensityVolume;
import net.minecraft.world.level.levelgen.densityfunction.SamplerContext;
import net.minecraft.world.level.levelgen.densityfunction.ScopedDensityBuffer;
import net.minecraft.world.level.levelgen.structure.BoundingBox;
import net.minecraft.world.level.levelgen.structure.pools.JigsawJunction;

/** The session owns counters only. A mode change cannot redirect an in-flight sample. */
public final class StructureBlend extends VerificationSession {
    private static volatile StructureBlend current = new StructureBlend(Mode.OFF);
    private final LongAdder volumes = new LongAdder();
    private final LongAdder skipped = new LongAdder();

    private StructureBlend(Mode mode) {
        super(mode);
    }

    public static StructureBlend active() {
        var session = current;
        return session.effectiveMode() == Mode.OFF ? null : session;
    }

    public boolean fill(Beardifier source, List<Beardifier.Rigid> pieces, List<JigsawJunction> links, BoundingBox box,
                        SamplerContext context, DensityBuffer out, DensityVolume v, Operation<Void> original) {
        if (failed() || box == null || source.getClass() != Beardifier.class
                || (out.getClass() != DensityBuffer.class && out.getClass() != ScopedDensityBuffer.class)
                || out.size() != v.size() || !BlendTiles.supported(v, pieces, links) || !v.intersects(box)) return false;

        boolean verify = verifying();
        DensityBuffer target = verify ? DensityBuffer.createUnpooled(v.size()) : out;
        long removed = BlendTiles.sample(source, pieces, links, box, context, target, v);
        if (verify) {
            original.call(context, out, v);
            for (int i = 0; i < v.size(); i++) {
                if (Float.floatToRawIntBits(target.get(i)) != Float.floatToRawIntBits(out.get(i))) {
                    mismatch();
                    break;
                }
            }
        }
        volumes.increment();
        skipped.add(removed);
        return true;
    }

    static void start(Mode mode) { current = new StructureBlend(mode); }
    static void clear() { start(current.effectiveMode()); }
    static String modeName() { return current.stateName(); }

    static String counters() {
        var session = current;
        return "volumes=" + session.volumes.sum() + " skipped=" + session.skipped.sum()
                + " mismatches=" + session.mismatches();
    }
}
