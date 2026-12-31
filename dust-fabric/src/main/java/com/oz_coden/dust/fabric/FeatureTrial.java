package com.oz_coden.dust.fabric;

import com.mojang.brigadier.builder.LiteralArgumentBuilder;
import java.util.Locale;
import java.util.concurrent.atomic.LongAdder;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.network.chat.Component;

/** Independent operator sessions. Only counters survive the call that records them. */
public final class FeatureTrial {
    public static final FeatureTrial PATHS = new FeatureTrial("paths", "paths", "nodes");
    public static final FeatureTrial WALK = new FeatureTrial("walk", "columns", "cells");
    public static final FeatureTrial GOALS = new FeatureTrial("goals", "passes", "locks");
    public static final FeatureTrial CONTACTS = new FeatureTrial("contacts", "scans", "still");
    public static final FeatureTrial COLLISIONS = new FeatureTrial("collisions", "checks", "shifts");
    public static final FeatureTrial ITEMS = new FeatureTrial("items", "checks", "clear");
    public static final FeatureTrial CANDIDATES = new FeatureTrial("candidates", "sections", "entries");
    public static final FeatureTrial SLOTS = new FeatureTrial("slots", "checked", "empty");

    enum Mode { OFF, VERIFY, ON }

    public static final class Session {
        private final Mode requested;
        private final LongAdder groups = new LongAdder();
        private final LongAdder work = new LongAdder();
        private final LongAdder fallback = new LongAdder();
        private final LongAdder mismatches = new LongAdder();
        private volatile boolean failed;

        private Session(Mode requested) { this.requested = requested; }

        private Mode effective() { return failed ? Mode.OFF : requested; }

        public boolean verifying() { return requested == Mode.VERIFY; }

        public void record(int count) {
            groups.increment();
            if (count != 0) work.add(count);
        }

        public void fallback() { fallback.increment(); }

        public void mismatch() {
            failed = true;
            mismatches.increment();
        }
    }

    private final String command;
    private final String groups;
    private final String work;
    private final Session disabled = new Session(Mode.OFF);
    private volatile Session current = disabled;

    FeatureTrial(String command, String groups, String work) {
        this.command = command;
        this.groups = groups;
        this.work = work;
    }

    public Session active() {
        var session = current;
        return session == disabled || session.failed ? null : session;
    }

    void clear() { start(current.effective()); }
    void start(Mode mode) {
        current = mode == Mode.OFF ? disabled : new Session(mode);
    }
    void enable() { start(Mode.ON); }

    void stop() { start(Mode.OFF); }
    String modeName() { return current.failed ? "failed" : current.effective().name().toLowerCase(Locale.ROOT); }

    LiteralArgumentBuilder<CommandSourceStack> command() {
        var root = Commands.literal(command).executes(ctx -> show(ctx.getSource()));
        for (Mode mode : Mode.values()) {
            root.then(Commands.literal(mode.name().toLowerCase(Locale.ROOT)).executes(ctx -> {
                start(mode);
                return show(ctx.getSource());
            }));
        }
        return root;
    }

    private int show(CommandSourceStack source) {
        source.sendSuccess(() -> Component.literal(report()), false);
        return 1;
    }

    String report() {
        var session = current;
        return "Dust | " + command + " "
                + session.effective().name().toLowerCase(Locale.ROOT)
                + " | " + groups + "=" + session.groups.sum() + " " + work + "=" + session.work.sum()
                + " fallback=" + session.fallback.sum() + " mismatches=" + session.mismatches.sum();
    }
}
