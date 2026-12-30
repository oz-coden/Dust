package com.oz_coden.dust.fabric;

import com.mojang.brigadier.builder.LiteralArgumentBuilder;
import com.oz_coden.dust.monitor.TickTrace;
import com.oz_coden.dust.monitor.TickTrace.Stage;
import java.lang.management.ManagementFactory;
import java.lang.management.ThreadMXBean;
import java.util.List;
import java.util.Locale;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.commands.arguments.IntegerArgument;
import net.minecraft.network.chat.Component;

/** Server-thread trace, independent of the asynchronous chunk profiler. */
public final class TraceProfile {
    private static final TickTrace TRACE = new TickTrace();
    private static Thread owner;
    private static ThreadMXBean threads;

    private TraceProfile() {}

    private static long cpu() {
        return threads.isCurrentThreadCpuTimeSupported() && threads.isThreadCpuTimeEnabled()
                ? threads.getCurrentThreadCpuTime() : -1;
    }

    static void begin(int tick, long now) {
        if (TRACE.active()) TRACE.begin(tick, now, cpu());
    }

    static void end(long now) {
        if (TRACE.active()) TRACE.end(now, cpu());
    }

    static void clear() {
        TRACE.clear();
        owner = null;
        threads = null;
    }

    public static boolean recording() {
        return Thread.currentThread() == owner && TRACE.recording();
    }

    public static void enter(Stage stage) {
        if (recording()) TRACE.enter(stage, System.nanoTime());
    }

    public static void leave(Stage stage) {
        if (recording()) TRACE.leave(stage, System.nanoTime());
    }

    public static void beginSave(int count) {
        if (recording()) {
            TRACE.observeSaveQueue(count);
            TRACE.enter(Stage.EAGER_SAVE, System.nanoTime());
        }
    }

    public static void beginSend(int count) {
        if (recording()) {
            TRACE.observeSendQueue(count);
            TRACE.enter(Stage.SEND, System.nanoTime());
        }
    }

    /** Immutable completed samples for local diagnostics on the server thread. */
    public static List<TickTrace.Sample> snapshot() {
        return owner == Thread.currentThread() ? TRACE.snapshot() : List.of();
    }

    static LiteralArgumentBuilder<CommandSourceStack> command() {
        return Commands.literal("trace")
                .executes(ctx -> show(ctx.getSource(), 0))
                .then(Commands.literal("start").executes(ctx -> {
                    if (TRACE.start()) {
                        owner = Thread.currentThread();
                        threads = ManagementFactory.getThreadMXBean();
                    }
                    return show(ctx.getSource(), 0);
                }))
                .then(Commands.literal("stop").executes(ctx -> {
                    TRACE.stop();
                    return show(ctx.getSource(), 0);
                }))
                .then(Commands.argument("number", IntegerArgument.integer(1, TickTrace.LIMIT))
                        .executes(ctx -> show(ctx.getSource(), IntegerArgument.getInteger(ctx, "number"))));
    }

    private static int show(CommandSourceStack source, int number) {
        if (number > TRACE.size()) {
            source.sendFailure(Component.literal("Dust | no completed trace sample #" + number));
            return 0;
        }
        var message = new StringBuilder("Dust | trace ").append(TRACE.active() ? "active" : "stopped")
                .append(" ticks=").append(TRACE.size()).append(" dropped=").append(TRACE.dropped());
        if (TRACE.size() > 0) {
            int index = number == 0 ? TRACE.slowestIndex() : number - 1;
            var sample = TRACE.sample(index);
            message.append(" #").append(index + 1).append(" serverTick=").append(sample.serverTick())
                    .append(" ms=").append(ms(sample.nanos())).append(" cpuMs=").append(ms(sample.cpuNanos()))
                    .append(" saveQueue=").append(sample.saveQueue()).append(" sendQueue=").append(sample.sendQueue());
            for (Stage stage : Stage.values()) {
                message.append(' ').append(stage.name().toLowerCase(Locale.ROOT)).append('=')
                        .append(ms(sample.nanos(stage)));
            }
        }
        source.sendSuccess(() -> Component.literal(message.toString()), false);
        return 1;
    }

    private static String ms(long nanos) {
        return nanos < 0 ? "n/a" : String.format(Locale.ROOT, "%.3f", nanos / 1e6);
    }
}
