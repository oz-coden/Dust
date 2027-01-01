package com.oz_coden.dust.server;

import com.oz_coden.dust.server.ServerFeature.Mode;
import java.util.concurrent.atomic.LongAdder;

/** Independent operator sessions. Only counters survive the call that records them. */
public final class FeatureTrial {
    public static final FeatureTrial ORES = new FeatureTrial("scans", "reused");
    public static final FeatureTrial NAVIGATION = new FeatureTrial("changes", "empty");
    public static final FeatureTrial PACKING = new FeatureTrial("sections", "reused");
    public static final FeatureTrial PATHS = new FeatureTrial("paths", "nodes");
    public static final FeatureTrial WALK = new FeatureTrial("columns", "cells");
    public static final FeatureTrial GOALS = new FeatureTrial("passes", "locks");
    public static final FeatureTrial CONTACTS = new FeatureTrial("scans", "still");
    public static final FeatureTrial COLLISIONS = new FeatureTrial("checks", "shifts");
    public static final FeatureTrial ITEMS = new FeatureTrial("checks", "clear");
    public static final FeatureTrial CANDIDATES = new FeatureTrial("sections", "entries");
    public static final FeatureTrial SLOTS = new FeatureTrial("checked", "empty");

    public static final class Session extends VerificationSession {
        private final LongAdder groups = new LongAdder();
        private final LongAdder work = new LongAdder();
        private final LongAdder fallback = new LongAdder();

        private Session(Mode requested) { super(requested); }

        public void record(int count) {
            groups.increment();
            if (count != 0) work.add(count);
        }

        public void fallback() { fallback.increment(); }
    }

    private final String groups;
    private final String work;
    private final Session disabled = new Session(Mode.OFF);
    private volatile Session current = disabled;

    public FeatureTrial(String groups, String work) {
        this.groups = groups;
        this.work = work;
    }

    public Session active() {
        var session = current;
        return session == disabled || session.failed() ? null : session;
    }

    public void clear() { start(current.effectiveMode()); }

    public void start(Mode mode) {
        current = mode == Mode.OFF ? disabled : new Session(mode);
    }

    public void stop() { start(Mode.OFF); }
    public String modeName() { return current.stateName(); }

    public String counters() {
        var session = current;
        return groups + "=" + session.groups.sum() + " " + work + "=" + session.work.sum()
                + " fallback=" + session.fallback.sum() + " mismatches=" + session.mismatches();
    }
}
