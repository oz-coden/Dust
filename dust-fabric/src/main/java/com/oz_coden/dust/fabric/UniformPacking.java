package com.oz_coden.dust.fabric;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.mojang.brigadier.builder.LiteralArgumentBuilder;
import com.oz_coden.dust.fabric.mixin.StrategyAccess;
import java.util.Locale;
import java.util.concurrent.atomic.LongAdder;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.network.chat.Component;
import net.minecraft.util.BitStorage;
import net.minecraft.util.ZeroBitStorage;
import net.minecraft.world.level.chunk.HashMapPalette;
import net.minecraft.world.level.chunk.Palette;
import net.minecraft.world.level.chunk.PaletteResize;
import net.minecraft.world.level.chunk.SingleValuePalette;
import net.minecraft.world.level.chunk.Strategy;

/** Skip only the redundant index buffer of a zero-bit 4,096-entry section. */
public final class UniformPacking {
    private enum Mode { OFF, VERIFY, ON }

    private static final class Session {
        final Mode mode;
        final LongAdder checked = new LongAdder();
        final LongAdder skipped = new LongAdder();
        final LongAdder mismatches = new LongAdder();
        volatile boolean failed;

        Session(Mode mode) {
            this.mode = mode;
        }

        Mode effective() { return failed ? Mode.OFF : mode; }
    }

    private static volatile Session current = new Session(Mode.OFF);
    private static final int[] NO_INDICES = new int[0];

    private UniformPacking() {}

    public static <T> int[] encode(BitStorage storage, Palette<T> source, Palette<T> target,
                                   Strategy<T> strategy, Operation<int[]> original) {
        var session = current;
        if (session.effective() == Mode.OFF
                || storage.getClass() != ZeroBitStorage.class || storage.getSize() != 4096
                || strategy.entryCount() != 4096 || source.getClass() != SingleValuePalette.class
                || source.getSize() != 1 || target.getClass() != HashMapPalette.class || target.getSize() != 0
                || ((StrategyAccess) strategy).dust$configuration(1).bitsInStorage() != 0) {
            return original.call(storage, source, target);
        }

        T only = source.valueFor(0);
        if (session.mode == Mode.VERIFY) {
            int[] indices = original.call(storage, source, target);
            session.checked.increment();
            if (target.getSize() != 1 || target.valueFor(0) != only || !zeros(indices)) {
                session.mismatches.increment();
                session.failed = true;
            }
            return indices;
        }

        // In 26.4.1 a packed palette of width zero never reads the intermediate indices.
        // Leave list creation, the empty optional, output encoding and release to pack().
        target.idFor(only, PaletteResize.noResizeExpected());
        session.skipped.increment();
        return NO_INDICES;
    }

    private static boolean zeros(int[] indices) {
        if (indices.length != 4096) return false;
        for (int index : indices) if (index != 0) return false;
        return true;
    }

    static void clear() {
        current = new Session(current.effective());
    }

    static void enable() { current = new Session(Mode.ON); }

    static void stop() {
        current = new Session(Mode.OFF);
    }

    static String modeName() {
        return current.failed ? "failed" : current.effective().name().toLowerCase(Locale.ROOT);
    }

    static LiteralArgumentBuilder<CommandSourceStack> command() {
        var command = Commands.literal("uniform").executes(ctx -> show(ctx.getSource()));
        for (Mode mode : Mode.values()) {
            command.then(Commands.literal(mode.name().toLowerCase(Locale.ROOT)).executes(ctx -> {
                current = new Session(mode);
                return show(ctx.getSource());
            }));
        }
        return command;
    }

    private static int show(CommandSourceStack source) {
        var session = current;
        source.sendSuccess(() -> Component.literal("Dust | uniform " + session.effective().name().toLowerCase(Locale.ROOT)
                + " | checked=" + session.checked.sum() + " skipped=" + session.skipped.sum()
                + " mismatches=" + session.mismatches.sum()), false);
        return 1;
    }
}
