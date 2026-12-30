package com.oz_coden.dust.fabric;

import com.oz_coden.dust.core.EagerSaveBudget;
import com.mojang.brigadier.builder.LiteralArgumentBuilder;
import java.util.Locale;
import java.util.function.BooleanSupplier;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.network.chat.Component;

/** Only the ordinary chunk tick carries a pass. All queue ownership stays with Minecraft. */
public final class SavePacing {
    private enum Mode { OFF, OBSERVE, ON, ADAPTIVE }

    private static SavePacing current = new SavePacing(Mode.OFF);
    private final Mode mode;
    private final EagerSaveBudget pressure = new EagerSaveBudget();
    private long ticks;
    private long plan5;
    private long plan10;
    private long candidates;
    private long limited;
    private long recovery;
    private long saves;
    private int peak;

    private SavePacing(Mode mode) { this.mode = mode; }

    static void begin(long now, long period) {
        if (current.tracking()) current.pressure.begin(now, period);
    }

    static void end(long now) {
        if (current.tracking() && current.pressure.end(now)) current.ticks++;
    }

    private boolean tracking() { return mode == Mode.ADAPTIVE || mode == Mode.OBSERVE; }

    public static final class Pass implements BooleanSupplier {
        private final BooleanSupplier budget;
        private final SavePacing session;
        private int count;
        private int queued = -1;
        private int cap;

        // The loop tests the constant repeatedly. Keep one decision for the entire invocation.
        public int limit(Window window, java.util.Set<?> queue, int vanilla) {
            if (queued < 0) queued = queue.size();
            // A busy tick may get no time or have no eligible saves. Do not spend a recovery slot.
            if (count == 0) return vanilla;
            if (cap == 0) cap = window.limit(this, queued, vanilla);
            return cap;
        }

        private Pass(BooleanSupplier budget, SavePacing session) {
            this.budget = budget;
            this.session = session;
        }

        @Override public boolean getAsBoolean() { return budget.getAsBoolean(); }

        public void saved() {
            session.saves++;
            session.peak = Math.max(session.peak, ++count);
        }
    }

    /** One per dimension, holding only a bounded count across calls. */
    public static final class Window {
        private SavePacing session;
        private int consecutive;

        public BooleanSupplier tag(BooleanSupplier budget) {
            if (session != current) {
                session = current;
                consecutive = 0;
            }
            if (current.mode == Mode.OFF) return budget;
            return new Pass(budget, current);
        }

        private int limit(Pass pass, int queued, int vanilla) {
            if (vanilla != EagerSaveBudget.FULL || queued <= 5 || queued > vanilla) {
                consecutive = 0;
                return vanilla;
            }
            var stats = pass.session;
            int proposed = stats.mode == Mode.ON ? 5 : stats.pressure.limit(System.nanoTime());
            if (queued <= proposed) {
                consecutive = 0;
                return vanilla;
            }
            if (consecutive == 3) {
                consecutive = 0;
                stats.recovery++;
                return vanilla;
            }
            consecutive++;
            stats.candidates++;
            if (proposed == 5) stats.plan5++;
            else stats.plan10++;
            if (stats.mode == Mode.OBSERVE) return vanilla;
            stats.limited++;
            return proposed;
        }
    }

    static void stop() { current = new SavePacing(Mode.OFF); }
    static void clear() { current = new SavePacing(current.mode); }
    static String modeName() { return current.mode.name().toLowerCase(Locale.ROOT); }

    static LiteralArgumentBuilder<CommandSourceStack> command() {
        var root = Commands.literal("pacing").executes(ctx -> show(ctx.getSource()));
        for (Mode mode : Mode.values()) {
            root.then(Commands.literal(mode.name().toLowerCase(Locale.ROOT)).executes(ctx -> {
                current = new SavePacing(mode);
                return show(ctx.getSource());
            }));
        }
        return root;
    }

    private static int show(CommandSourceStack source) {
        var s = current;
        source.sendSuccess(() -> Component.literal("Dust | pacing " + modeName()
                + " | candidates=" + s.candidates + " limited=" + s.limited + " recovery=" + s.recovery
                + " ticks=" + s.ticks + " target=" + (s.mode == Mode.ON ? 5 : s.pressure.target())
                + " plan5=" + s.plan5 + " plan10=" + s.plan10
                + " saves=" + s.saves + " peak=" + s.peak), false);
        return 1;
    }
}
