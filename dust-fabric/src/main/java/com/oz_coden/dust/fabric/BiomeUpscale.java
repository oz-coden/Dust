package com.oz_coden.dust.fabric;

import com.mojang.brigadier.builder.LiteralArgumentBuilder;
import com.oz_coden.dust.optimization.BiomeCell;
import java.util.Locale;
import java.util.concurrent.atomic.LongAdder;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.core.Holder;
import net.minecraft.network.chat.Component;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.biome.CachedChunkBiomeResolver;
import net.minecraft.world.level.chunk.PalettedContainer;

/** A cell captures one session. Old workers cannot publish into a new report. */
public final class BiomeUpscale {
    private enum Mode { OFF, VERIFY, ON }

    private static final ThreadLocal<Scratch> LOCAL = ThreadLocal.withInitial(Scratch::new);
    private static volatile BiomeUpscale current = new BiomeUpscale(Mode.OFF);
    private final Mode mode;
    private final LongAdder cells = new LongAdder();
    private final LongAdder blocks = new LongAdder();
    private final LongAdder mismatches = new LongAdder();
    private volatile boolean failed;

    private BiomeUpscale(Mode mode) {
        this.mode = mode;
    }

    private static final class Scratch {
        final BiomeCell cell = new BiomeCell();
        boolean busy;
    }

    public static BiomeUpscale active() {
        BiomeUpscale session = current;
        return session.mode == Mode.OFF || session.failed ? null : session;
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
        if (failed) return true;
        boolean verify = mode == Mode.VERIFY;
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
                            mismatches.increment();
                            failed = true;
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

    private Mode effectiveMode() {
        return failed ? Mode.OFF : mode;
    }

    static void clear() {
        current = new BiomeUpscale(current.effectiveMode());
    }

    static void enable() { current = new BiomeUpscale(Mode.ON); }

    static void stop() {
        current = new BiomeUpscale(Mode.OFF);
    }

    static String modeName() {
        return current.failed ? "failed" : current.effectiveMode().name().toLowerCase(Locale.ROOT);
    }

    static LiteralArgumentBuilder<CommandSourceStack> command() {
        var command = Commands.literal("biomes").executes(ctx -> show(ctx.getSource()));
        for (Mode mode : Mode.values()) {
            command.then(Commands.literal(mode.name().toLowerCase(Locale.ROOT)).executes(ctx -> {
                current = new BiomeUpscale(mode);
                return show(ctx.getSource());
            }));
        }
        return command;
    }

    private static int show(CommandSourceStack source) {
        BiomeUpscale session = current;
        source.sendSuccess(() -> Component.literal("Dust | biomes "
                + session.effectiveMode().name().toLowerCase(Locale.ROOT)
                + " | cells=" + session.cells.sum() + " blocks=" + session.blocks.sum()
                + " mismatches=" + session.mismatches.sum()), false);
        return 1;
    }
}
