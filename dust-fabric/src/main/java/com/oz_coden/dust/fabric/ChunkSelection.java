package com.oz_coden.dust.fabric;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.mojang.brigadier.builder.LiteralArgumentBuilder;
import com.oz_coden.dust.optimization.CandidateFilter;
import it.unimi.dsi.fastutil.longs.LongOpenHashSet;
import it.unimi.dsi.fastutil.longs.LongSet;
import it.unimi.dsi.fastutil.longs.LongSpliterator;
import java.util.Locale;
import java.util.stream.Collector;
import java.util.stream.Stream;
import java.util.stream.StreamSupport;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.network.chat.Component;
import net.minecraft.world.level.ChunkPos;

/** Server-thread controls for the optional send selection experiment. */
public final class ChunkSelection {
    private enum Mode { OFF, VERIFY, ON }

    private static Mode mode = Mode.OFF;
    private static long checked;
    private static long mismatches;
    private static long applied;
    private static boolean failed;

    private ChunkSelection() {}

    public static Object collect(LongSet pending, int quota, ChunkPos center, Stream<Long> source,
                                 Collector<Long, ?, ?> least, Operation<Object> original) {
        if (mode == Mode.OFF || pending.getClass() != LongOpenHashSet.class || source.isParallel()
                || !CandidateFilter.eligible(pending.size(), quota)) {
            return original.call(source, least);
        }
        if (mode == Mode.VERIFY) {
            Object baseline = original.call(source, least);
            checked++;
            try {
                Object candidate = CandidateFilter.collect(pending.spliterator(), quota, center::distanceSquared, least);
                if (baseline.equals(candidate)) return baseline;
            } catch (RuntimeException error) {
                // The game has already produced its result. Stop the experiment if the probe failed.
                System.getLogger("Dust").log(System.Logger.Level.WARNING, "Selection check failed", error);
            }
            failed = true;
            mismatches++;
            mode = Mode.OFF;
            return baseline;
        }
        // Only consume a direct primitive source. Preserve any intervening stream stages.
        var input = source.spliterator();
        if (!(input instanceof LongSpliterator keys) || input.getExactSizeIfKnown() != pending.size()) {
            return original.call(StreamSupport.stream(input, false), least);
        }
        Object result = CandidateFilter.collect(keys, quota, center::distanceSquared, least);
        applied++;
        return result;
    }

    static void clear() {
        failed = false;
        checked = mismatches = applied = 0;
    }

    static void enable() { failed = false; mode = Mode.ON; }

    static void stop() {
        failed = false;
        mode = Mode.OFF;
    }

    static String modeName() {
        return failed ? "failed" : mode.name().toLowerCase(Locale.ROOT);
    }

    static LiteralArgumentBuilder<CommandSourceStack> command() {
        var command = Commands.literal("selection").executes(ctx -> show(ctx.getSource()));
        for (Mode requested : Mode.values()) {
            command.then(Commands.literal(requested.name().toLowerCase(Locale.ROOT)).executes(ctx -> {
                failed = false;
                mode = requested;
                return show(ctx.getSource());
            }));
        }
        return command;
    }

    private static int show(CommandSourceStack source) {
        source.sendSuccess(() -> Component.literal("Dust | selection " + mode.name().toLowerCase(Locale.ROOT)
                + " | checked=" + checked + " mismatches=" + mismatches + " applied=" + applied), false);
        return 1;
    }
}
