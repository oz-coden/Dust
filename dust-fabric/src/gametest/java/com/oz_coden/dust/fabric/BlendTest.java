package com.oz_coden.dust.fabric;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import java.util.ArrayList;
import java.util.List;
import java.util.function.UnaryOperator;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.world.level.levelgen.Beardifier;
import net.minecraft.world.level.levelgen.Beardifier.Rigid;
import net.minecraft.world.level.levelgen.densityfunction.DensityBuffer;
import net.minecraft.world.level.levelgen.densityfunction.DensityVolume;
import net.minecraft.world.level.levelgen.densityfunction.SamplerContext;
import net.minecraft.world.level.levelgen.structure.BoundingBox;
import net.minecraft.world.level.levelgen.structure.TerrainAdjustment;
import net.minecraft.world.level.levelgen.structure.pools.JigsawJunction;
import net.minecraft.world.level.levelgen.structure.pools.StructureTemplatePool;

final class BlendTest {
    private BlendTest() {}

    static void check(GameTestHelper test, UnaryOperator<String> command) {
        var context = SamplerContext.EMPTY_UNCACHED;
        var v = new DensityVolume(16, 384, 16, -23, -64, 33, 1, 1, 1);
        var out = DensityBuffer.createUnpooled(v.size());
        var reference = DensityBuffer.createUnpooled(v.size());
        var pieces = new ArrayList<Rigid>();
        var links = new ArrayList<JigsawJunction>();
        for (var adjustment : TerrainAdjustment.values()) {
            pieces.add(new Rigid(new BoundingBox(-31, 6, 33, -26, 30, 43), adjustment, -22));
            pieces.add(new Rigid(new BoundingBox(-9, 45, 39, -2, 49, 48), adjustment, 21));
        }
        // Both ends of the 24-wide kernel, tile seams and multiple contributions at the same position.
        for (int dx : new int[]{-13, -12, -11, 0, 4, 8, 11, 12, 13, 27}) {
            links.add(new JigsawJunction(-23 + dx, 17 + dx, 42, 0, StructureTemplatePool.Projection.RIGID));
        }
        var bounds = new BoundingBox(-22, -28, 34, -8, 99, 45);
        var source = new Beardifier(List.copyOf(pieces), List.copyOf(links), bounds);
        test.assertTrue(command.apply("blend").startsWith("Dust | blend off"), "Unexpected blend mode");
        source.sampleVolume(context, reference, v);
        test.assertTrue(command.apply("blend verify").contains("blend verify"), "No blend verification");
        source.sampleVolume(context, out, v);
        same(test, reference, out);
        String verified = command.apply("blend");
        test.assertTrue(verified.matches("Dust .+volumes=1 skipped=[1-9][0-9]* mismatches=0"), verified);
        command.apply("blend on");
        out.fill(Float.NaN);
        source.sampleVolume(context, out, v);
        same(test, reference, out);
        String enabled = command.apply("blend");
        test.assertTrue(enabled.matches("Dust .+volumes=1 skipped=[1-9][0-9]* mismatches=0"), enabled);

        var small = new Beardifier(List.of(pieces.get(1)), List.of(), bounds);
        small.sampleVolume(context, out, v);
        var coarse = new DensityVolume(16, 384, 16, -23, -64, 33, 2, 1, 1);
        source.sampleVolume(context, out, coarse);
        test.assertTrue(command.apply("blend").equals(enabled), "Unsupported input counted");
        test.assertTrue(!BlendTiles.supported(v, java.util.Collections.nCopies(257, pieces.getFirst()), links),
                "Unbounded candidate list");
        var overflow = new Rigid(bounds, TerrainAdjustment.BEARD_THIN, Integer.MAX_VALUE);
        test.assertTrue(!BlendTiles.supported(v, List.of(overflow), links), "Unsupported shifted ground");

        command.apply("blend verify");
        Operation<Void> changed = args -> {
            ((DensityBuffer) args[1]).fill(-0.0f);
            return null;
        };
        test.assertTrue(StructureBlend.active().fill(source, pieces, links, bounds, context, out, v, changed),
                "Verification skipped");
        String stopped = command.apply("blend");
        test.assertTrue(stopped.startsWith("Dust | blend failed") && stopped.endsWith("mismatches=1")
                && Float.floatToRawIntBits(out.get(0)) == Float.floatToRawIntBits(-0.0f), stopped);
        command.apply("reset");
        test.assertTrue(command.apply("blend").endsWith("off | volumes=0 skipped=0 mismatches=0"), "Stale blend state");
    }

    private static void same(GameTestHelper test, DensityBuffer expected, DensityBuffer actual) {
        int nonzero = 0;
        for (int i = 0; i < expected.size(); i++) {
            if (Float.floatToRawIntBits(expected.get(i)) != Float.floatToRawIntBits(actual.get(i))) {
                throw new AssertionError("Different blend at index " + i);
            }
            if (expected.get(i) != 0.0f) nonzero++;
        }
        test.assertTrue(nonzero > 0, "Empty blend fixture");
    }
}
