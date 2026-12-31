package com.oz_coden.dust.fabric;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.mojang.brigadier.builder.LiteralArgumentBuilder;
import com.oz_coden.dust.fabric.mixin.SmearAccess;
import java.util.Locale;
import java.util.concurrent.atomic.LongAdder;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.network.chat.Component;
import net.minecraft.world.level.levelgen.densityfunction.DensityBuffer;
import net.minecraft.world.level.levelgen.densityfunction.DensityVolume;
import net.minecraft.world.level.levelgen.densityfunction.ScopedDensityBuffer;
import net.minecraft.world.level.levelgen.synth.GradientNoise;
import net.minecraft.world.level.levelgen.synth.PerlinNoise;
import net.minecraft.world.level.levelgen.synth.SmearedPerlinNoise;

/** One session per switch. Workers only retain a fixed-size, numeric scratch space. */
public final class TerrainNoise {
    private enum Mode { OFF, VERIFY, ON }

    private static final ThreadLocal<Scratch> LOCAL = ThreadLocal.withInitial(Scratch::new);
    private static volatile TerrainNoise current = new TerrainNoise(Mode.OFF);
    private final Mode mode;
    private final LongAdder plain = new LongAdder();
    private final LongAdder smeared = new LongAdder();
    private final LongAdder mismatches = new LongAdder();
    private volatile boolean failed;

    private TerrainNoise(Mode mode) {
        this.mode = mode;
    }

    private static final class Scratch {
        final NoiseColumns.Plan plan = new NoiseColumns.Plan();
        float[] candidate;
        boolean busy;
    }

    public static TerrainNoise active() {
        var session = current;
        return session.effectiveMode() == Mode.OFF ? null : session;
    }

    // Limit adjacent samples to half a lattice cell, so consecutive heights share gradients.
    static boolean supported(DensityVolume v, double horizontal, double vertical, float amplitude) {
        return v.sizeX() == NoiseColumns.WIDTH && v.sizeZ() == NoiseColumns.WIDTH
                && v.sizeY() == NoiseColumns.HEIGHT && v.stepBlockX() == 4 && v.stepBlockZ() == 4
                && v.stepBlockY() == 8 && vertical > 0 && vertical <= 0.0625
                && horizontal > 0 && horizontal <= 64 && Float.isFinite(amplitude);
    }

    /** Return false before touching either buffer to delegate the entire call to Minecraft. */
    @SuppressWarnings("deprecation")
    public boolean fill(GradientNoise noise, byte[] table, double ox, double oy, double oz,
                        DensityBuffer buffer, DensityVolume volume, double horizontal, double vertical,
                        float amplitude, Operation<Void> original) {
        if (!supported(volume, horizontal, vertical, amplitude) || failed
                || (buffer.getClass() != DensityBuffer.class && buffer.getClass() != ScopedDensityBuffer.class)
                || buffer.size() != NoiseColumns.POINTS) return false;
        SmearAccess smear = null;
        if (noise.getClass() == SmearedPerlinNoise.class && noise instanceof SmearAccess access) {
            smear = access;
        } else if (noise.getClass() != PerlinNoise.class) {
            return false;
        }

        var scratch = LOCAL.get();
        if (scratch.busy) return false;
        scratch.busy = true;
        try {
            var values = buffer.asArrayUnsafe();
            var target = values;
            if (mode == Mode.VERIFY) {
                if (scratch.candidate == null) scratch.candidate = new float[NoiseColumns.POINTS];
                target = scratch.candidate;
                System.arraycopy(values, 0, target, 0, NoiseColumns.POINTS);
            }
            scratch.plan.prepare(volume, vertical, oy, smear);
            NoiseColumns.accumulate(scratch.plan, target, volume, horizontal, amplitude, table, ox, oz);
            if (mode == Mode.VERIFY) {
                original.call(buffer, volume, horizontal, vertical, amplitude);
                compare(values, target);
            }
            (smear == null ? plain : smeared).increment();
            return true;
        } finally {
            scratch.busy = false;
        }
    }

    private void compare(float[] values, float[] candidate) {
        for (int i = 0; i < NoiseColumns.POINTS; i++) {
            if (Float.floatToRawIntBits(values[i]) != Float.floatToRawIntBits(candidate[i])) {
                mismatches.increment();
                failed = true;
                return;
            }
        }
    }

    private Mode effectiveMode() {
        return failed ? Mode.OFF : mode;
    }

    static void clear() {
        current = new TerrainNoise(current.effectiveMode());
    }

    static void enable() { current = new TerrainNoise(Mode.ON); }

    static void stop() {
        current = new TerrainNoise(Mode.OFF);
    }

    static String modeName() {
        return current.failed ? "failed" : current.effectiveMode().name().toLowerCase(Locale.ROOT);
    }

    static LiteralArgumentBuilder<CommandSourceStack> command() {
        var command = Commands.literal("noise").executes(ctx -> show(ctx.getSource()));
        for (Mode mode : Mode.values()) {
            command.then(Commands.literal(mode.name().toLowerCase(Locale.ROOT)).executes(ctx -> {
                current = new TerrainNoise(mode);
                return show(ctx.getSource());
            }));
        }
        return command;
    }

    private static int show(CommandSourceStack source) {
        var session = current;
        source.sendSuccess(() -> Component.literal("Dust | noise "
                + session.effectiveMode().name().toLowerCase(Locale.ROOT)
                + " | plain=" + session.plain.sum() + " smeared=" + session.smeared.sum()
                + " mismatches=" + session.mismatches.sum()), false);
        return 1;
    }
}
