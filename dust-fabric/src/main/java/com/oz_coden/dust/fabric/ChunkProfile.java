package com.oz_coden.dust.fabric;

import com.mojang.brigadier.builder.LiteralArgumentBuilder;
import com.oz_coden.dust.monitor.ChunkTimings;
import com.oz_coden.dust.monitor.ChunkTimings.Mark;
import com.oz_coden.dust.monitor.ChunkTimings.Stage;
import com.oz_coden.dust.monitor.TickPhases;
import java.util.IdentityHashMap;
import java.util.Locale;
import java.util.Map;
import java.util.concurrent.CompletableFuture;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.network.chat.Component;
import net.minecraft.world.level.chunk.status.ChunkPyramid;
import net.minecraft.world.level.chunk.status.ChunkStatus;
import net.minecraft.world.level.chunk.status.ChunkStep;

/** Adapter for the optional profile. Never keeps game objects from a particular request. */
public final class ChunkProfile {
    static final ChunkTimings TIMINGS = new ChunkTimings(System::nanoTime);

    static final TickProbe TICKS = new TickProbe();

    private static boolean armed;

    private ChunkProfile() {}

    static void clear() {
        armed = false;
        TIMINGS.clear();
        TICKS.clear();
    }

    public static boolean beginAutosave() {
        if (!armed) return false;
        armed = false;
        return TIMINGS.start();
    }

    public static void endAutosave() {
        TIMINGS.stop();
    }

    public static TickPhases serverPhases() {
        return TIMINGS.isActive() ? TICKS.current() : null;
    }

    public static Mark begin() {
        return TIMINGS.begin();
    }

    public static void finish(Mark mark, Stage stage) {
        TIMINGS.finish(mark, stage);
    }

    public static void followStep(Mark mark, ChunkStep step, CompletableFuture<?> result) {
        if (mark == null) return;
        Stage stage = step.targetStatus() == ChunkStatus.EMPTY ? Stage.INITIAL_LOAD
                : Steps.TYPES.getOrDefault(step, Stage.OTHER);
        TIMINGS.follow(mark, stage, result);
    }

    public static void followWrite(Mark mark, CompletableFuture<?> result) {
        TIMINGS.follow(mark, Stage.SAVE_REQUEST, result);
    }

    // Minecraft selects one of two step instances for each status. A saved chunk can
    // progress through a loading step without running the corresponding generator.
    private static final class Steps {
        static final Map<ChunkStep, Stage> TYPES = new IdentityHashMap<>();
        static {
            register(ChunkStatus.STRUCTURE_STARTS, Stage.STRUCTURE_STARTS);
            register(ChunkStatus.STRUCTURE_REFERENCES, Stage.STRUCTURE_REFERENCES);
            register(ChunkStatus.NOISE_BIOMES, Stage.NOISE_BIOMES);
            register(ChunkStatus.BIOMES, Stage.BIOMES);
            register(ChunkStatus.TERRAIN, Stage.TERRAIN);
            register(ChunkStatus.FEATURES, Stage.FEATURES);
            register(ChunkStatus.INITIALIZE_LIGHT, Stage.INITIALIZE_LIGHT);
            register(ChunkStatus.LIGHT, Stage.LIGHT);
            register(ChunkStatus.SPAWN, Stage.SPAWN);
            register(ChunkStatus.FULL, Stage.FULL);
        }

        private static void register(ChunkStatus status, Stage stage) {
            TYPES.put(ChunkPyramid.LOADING_PYRAMID.getStepTo(status), Stage.RESTORE);
            TYPES.put(ChunkPyramid.GENERATION_PYRAMID.getStepTo(status), stage);
        }
    }

    static LiteralArgumentBuilder<CommandSourceStack> command() {
        return Commands.literal("timings")
                .executes(ctx -> show(ctx.getSource()))
                .then(Commands.literal("autosave").executes(ctx -> {
                    if (TIMINGS.isActive()) {
                        ctx.getSource().sendSuccess(() -> Component.literal("Dust | timings already active"), false);
                        return 1;
                    }
                    clear();
                    armed = true;
                    return show(ctx.getSource());
                }))
                .then(Commands.literal("start").executes(ctx -> {
                    armed = false;
                    boolean started = TIMINGS.start();
                    if (started) TICKS.start();
                    String message = started ? "started for up to " + ChunkTimings.MAX_TICKS + " ticks"
                            : "already active";
                    ctx.getSource().sendSuccess(() -> Component.literal("Dust | timings " + message), false);
                    return 1;
                }))
                .then(Commands.literal("stop").executes(ctx -> {
                    armed = false;
                    TIMINGS.stop();
                    return show(ctx.getSource());
                }));
    }

    private static int show(CommandSourceStack source) {
        if (armed) {
            source.sendSuccess(() -> Component.literal("Dust | timings waiting for next autosave"), false);
            return 1;
        }
        var s = TIMINGS.snapshot();
        var message = new StringBuilder("Dust | timings ").append(s.active() ? "active" : "stopped")
                .append(" | ticks=").append(s.ticks()).append(" pending=").append(s.pending())
                .append(" failed=").append(s.failed()).append(" skipped=").append(s.skipped());
        if (s.rows().isEmpty()) message.append(s.active() ? " | no completed samples" : " | /dust timings start");
        TICKS.appendTo(message);
        for (var row : s.rows()) {
            message.append(String.format(Locale.ROOT, "\n%s n=%d | ms avg=%.3f p95=%.3f max=%.3f",
                    row.stage().name().toLowerCase(Locale.ROOT), row.count(),
                    row.total() / 1e6 / row.count(), row.p95() / 1e6, row.max() / 1e6));
        }
        source.sendSuccess(() -> Component.literal(message.toString()), false);
        return 1;
    }
}
