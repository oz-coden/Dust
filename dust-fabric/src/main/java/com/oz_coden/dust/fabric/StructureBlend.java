package com.oz_coden.dust.fabric;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.mojang.brigadier.builder.LiteralArgumentBuilder;
import java.util.List;
import java.util.Locale;
import java.util.concurrent.atomic.LongAdder;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.network.chat.Component;
import net.minecraft.world.level.levelgen.Beardifier;
import net.minecraft.world.level.levelgen.densityfunction.DensityBuffer;
import net.minecraft.world.level.levelgen.densityfunction.DensityVolume;
import net.minecraft.world.level.levelgen.densityfunction.SamplerContext;
import net.minecraft.world.level.levelgen.densityfunction.ScopedDensityBuffer;
import net.minecraft.world.level.levelgen.structure.BoundingBox;
import net.minecraft.world.level.levelgen.structure.pools.JigsawJunction;

/** The session owns counters only. A mode change cannot redirect an in-flight sample. */
public final class StructureBlend {
    private enum Mode { OFF, VERIFY, ON }

    private static volatile StructureBlend current = new StructureBlend(Mode.OFF);
    private final Mode mode;
    private final LongAdder volumes = new LongAdder();
    private final LongAdder skipped = new LongAdder();
    private final LongAdder mismatches = new LongAdder();
    private volatile boolean failed;

    private StructureBlend(Mode mode) {
        this.mode = mode;
    }

    public static StructureBlend active() {
        var session = current;
        return session.effectiveMode() == Mode.OFF ? null : session;
    }

    public boolean fill(Beardifier source, List<Beardifier.Rigid> pieces, List<JigsawJunction> links, BoundingBox box,
                        SamplerContext context, DensityBuffer out, DensityVolume v, Operation<Void> original) {
        if (failed || box == null || source.getClass() != Beardifier.class
                || (out.getClass() != DensityBuffer.class && out.getClass() != ScopedDensityBuffer.class)
                || out.size() != v.size() || !BlendTiles.supported(v, pieces, links) || !v.intersects(box)) return false;

        boolean verify = mode == Mode.VERIFY;
        DensityBuffer target = verify ? DensityBuffer.createUnpooled(v.size()) : out;
        long removed = BlendTiles.sample(source, pieces, links, box, context, target, v);
        if (verify) {
            original.call(context, out, v);
            for (int i = 0; i < v.size(); i++) {
                if (Float.floatToRawIntBits(target.get(i)) != Float.floatToRawIntBits(out.get(i))) {
                    failed = true;
                    mismatches.increment();
                    break;
                }
            }
        }
        volumes.increment();
        skipped.add(removed);
        return true;
    }

    private Mode effectiveMode() {
        return failed ? Mode.OFF : mode;
    }

    static void clear() {
        current = new StructureBlend(current.effectiveMode());
    }

    static void enable() { current = new StructureBlend(Mode.ON); }

    static void stop() {
        current = new StructureBlend(Mode.OFF);
    }

    static String modeName() {
        return current.failed ? "failed" : current.effectiveMode().name().toLowerCase(Locale.ROOT);
    }

    static LiteralArgumentBuilder<CommandSourceStack> command() {
        var command = Commands.literal("blend").executes(ctx -> show(ctx.getSource()));
        for (Mode mode : Mode.values()) {
            command.then(Commands.literal(mode.name().toLowerCase(Locale.ROOT)).executes(ctx -> {
                current = new StructureBlend(mode);
                return show(ctx.getSource());
            }));
        }
        return command;
    }

    private static int show(CommandSourceStack source) {
        var session = current;
        source.sendSuccess(() -> Component.literal("Dust | blend "
                + session.effectiveMode().name().toLowerCase(Locale.ROOT)
                + " | volumes=" + session.volumes.sum() + " skipped=" + session.skipped.sum()
                + " mismatches=" + session.mismatches.sum()), false);
        return 1;
    }
}
