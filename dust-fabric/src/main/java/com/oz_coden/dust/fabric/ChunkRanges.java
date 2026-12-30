package com.oz_coden.dust.fabric;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.mojang.brigadier.builder.LiteralArgumentBuilder;
import com.oz_coden.dust.optimization.RangeResults;
import java.util.List;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.atomic.LongAdder;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.network.chat.Component;

/** One counter set per command session. Never retains chunk lists or futures. */
public final class ChunkRanges {
    private static volatile ChunkRanges active;
    private final LongAdder small = new LongAdder();
    private final LongAdder large = new LongAdder();
    private final LongAdder fallback = new LongAdder();

    private ChunkRanges() {}

    public static <T> CompletableFuture<List<T>> collect(List<? extends CompletableFuture<T>> requests,
                                                         Operation<CompletableFuture<List<T>>> original) {
        var session = active;
        if (session != null) {
            var result = RangeResults.combine(requests);
            if (result != null) {
                (requests.size() == 9 ? session.small : session.large).increment();
                return result;
            }
            session.fallback.increment();
        }
        return original.call(requests);
    }

    static void enable() { active = new ChunkRanges(); }

    static void stop() { active = null; }
    static void clear() { if (active != null) active = new ChunkRanges(); }
    static String modeName() { return active == null ? "off" : "on"; }

    static LiteralArgumentBuilder<CommandSourceStack> command() {
        return Commands.literal("ranges").executes(ctx -> show(ctx.getSource()))
                .then(Commands.literal("on").executes(ctx -> {
                    active = new ChunkRanges();
                    return show(ctx.getSource());
                }))
                .then(Commands.literal("off").executes(ctx -> {
                    stop();
                    return show(ctx.getSource());
                }));
    }

    private static int show(CommandSourceStack source) {
        var session = active;
        String message = session == null ? "off | grid3=0 grid5=0 fallback=0"
                : "on | grid3=" + session.small.sum() + " grid5=" + session.large.sum()
                        + " fallback=" + session.fallback.sum();
        source.sendSuccess(() -> Component.literal("Dust | ranges " + message), false);
        return 1;
    }
}
