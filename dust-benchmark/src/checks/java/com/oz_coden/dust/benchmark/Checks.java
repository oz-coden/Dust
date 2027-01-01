package com.oz_coden.dust.benchmark;

import com.oz_coden.dust.client.BatchPlan;
import com.oz_coden.dust.client.DetailPolicy;
import com.oz_coden.dust.client.DetailPolicy.Outline;
import com.oz_coden.dust.server.ServerCadence;
import com.oz_coden.dust.client.FrameSamples;
import com.oz_coden.dust.client.WallProjection;
import com.oz_coden.dust.network.ReuseWindow;
import com.oz_coden.dust.network.ChunkHistory;
import com.oz_coden.dust.server.FeatureTrial;
import com.oz_coden.dust.server.TargetCursor;
import com.oz_coden.dust.server.MapCadence;
import com.oz_coden.dust.server.ServerFeature;
import com.oz_coden.dust.server.ServerPolicy;
import java.util.List;
import com.oz_coden.dust.core.TickBudget;
import com.oz_coden.dust.core.Work;
import com.oz_coden.dust.optimization.FairQueue;
import static com.oz_coden.dust.core.Scheduler.Admission.*;
import static com.oz_coden.dust.core.Work.Priority.*;

public final class Checks {
    private static void history() {
        var auto = new ChunkHistory.Sender(4, 16);
        var rxAuto = new ChunkHistory.Receiver();
        for (int i : new int[]{0, 1, 2, 0, 1, 2, 0, 1, 2}) {
            byte[] bytes = {(byte) i, 1, 2, 3};
            var frame = auto.offer(new ChunkHistory.Key("loop", i), bytes);
            check(java.util.Arrays.equals(rxAuto.accept(frame), bytes)
                    && auto.retained() == rxAuto.retained() && auto.retained() <= auto.budget(), "adaptive sync");
            auto.acknowledge(frame.revision());
        }
        check(auto.budget() == 16 && auto.offer(new ChunkHistory.Key("loop", 0),
                new byte[]{0, 1, 2, 3}).reference(), "adaptive hit");
        var key = new ChunkHistory.Key("base", 3);
        var other = new ChunkHistory.Key("end", 3);
        var out = new ChunkHistory.Sender(8);
        var in = new ChunkHistory.Receiver();
        byte[] block = {1, 2, 3, 4};
        var first = out.offer(key, block);
        block[0] = 9;
        check(!first.reference() && in.accept(first)[0] == 1, "owned baseline");
        block[0] = 1;
        check(out.offer(key, block) == null, "no reference before receipt");
        out.acknowledge(first.revision());
        var hit = out.offer(key, block);
        check(hit.reference() && java.util.Arrays.equals(in.accept(hit), block), "exact retransmission");
        in = new ChunkHistory.Receiver();
        check(in.accept(hit) == null && key.equals(out.missing(hit.revision()))
                && out.missing(hit.revision()) == null, "one retry per issued reference");
        var foreign = out.offer(other, block);
        check(!foreign.reference(), "foreign dimension");
        in.accept(foreign);
        block[1] = 5;
        var update = out.offer(key, block);
        check(!update.reference() && in.accept(update)[1] == 5 && in.retained() == 8, "updated content");
        check(out.offer(key, new byte[9]) == null, "bypass oversized");
        for (int i = 0; i < 1300; i++) {
            var full = out.offer(new ChunkHistory.Key("s", i), new byte[4]);
            in.accept(full);
            check(in.retained() == out.retained() && in.retained() <= 8, "bounded churn");
        }
        check(in.accept(hit) == null, "expired id");
    }

    private static void check(boolean condition, String label) {
        if (!condition) throw new AssertionError(label);
    }

    private static void terrainReplay() {
        history();
        var replay = new TerrainReplay(256);
        byte[] data = new byte[128];
        check(replay.transfer("a", 1, data).kind() == TerrainReplay.Kind.FULL, "cold");
        check(replay.transfer("a", 1, data).kind() == TerrainReplay.Kind.SAME, "repeat");
        data[64]++;
        check(replay.transfer("a", 1, data).kind() == TerrainReplay.Kind.PATCH, "mutable input");
        check(replay.transfer("b", 1, data).kind() == TerrainReplay.Kind.FULL, "dimension");
        replay.forgetReceiver();
        check(replay.transfer("a", 1, data).retried(), "missing client base");
        replay.transfer("c", 1, data);
        check(replay.transfer("b", 1, data).kind() == TerrainReplay.Kind.FULL, "eviction");
        replay.reset();
        check(replay.retained() == 0, "reset");
        var random = new java.util.Random(16);
        for (int i = 0; i < 4096; i++) {
            data = java.util.Arrays.copyOf(data, random.nextInt(300));
            if (data.length > 0) data[random.nextInt(data.length)]++;
            replay.transfer("a", i % 3, data);
            if (i % 31 == 0) replay.forgetReceiver();
            check(replay.retained() <= 512, "bounded replay");
        }
    }

    private static void budget() {
        TickBudget b = new TickBudget(50, 5);
        check(b.available(30, 20, 0) == 15, "prediction");
        check(b.available(20, 44, 5) == 1, "wall clock");
        check(b.available(30, 44, 14) == 1, "no double charge");
        check(b.available(46, 0, 0) == 0, "overload");
        check(b.available(0, 51, 2) == 0, "late tick");
    }

    private static void sharing() {
        FairQueue q = new FairQueue(2, 4);
        Work a = new Work("shared", "a", PREFETCH, 3);
        Work b = new Work("shared", "b", NEAR, 3);
        check(q.offer(a) == ACCEPTED && q.offer(b) == SHARED, "coalescing");
        check(q.offer(a) == DUPLICATE, "duplicate at capacity");
        check(q.offer(new Work("extra", "a", NORMAL, 1)) == FULL, "bounded");
        check(q.cancel("shared", "a") && q.pending() == 1, "retain consumer");
        check(!q.cancel("shared", "a"), "idempotent");
        check(q.poll(2) == null && b.equals(q.poll(3)), "transfer and fit");
        try {
            q.cancel("shared", "b");
            throw new AssertionError("cancel running");
        } catch (IllegalStateException expected) {
            q.complete(3);
        }
        check(q.offer(b) == ACCEPTED && q.cancel("shared", "b"), "reuse");
        check(q.pending() == 0 && q.poll(100) == null, "last consumer");
    }

    private static void rotation() {
        FairQueue q = new FairQueue(32, 4);
        for (int i = 0; i < 8; i++) {
            q.offer(new Work("a" + i, "a", NORMAL, 1));
            q.offer(new Work("b" + i, "b", NORMAL, 2));
        }
        q.offer(new Work("urgent", "a", NEAR, 1));
        check(q.poll(10).key().equals("urgent"), "priority");
        q.complete(4);
        check(q.poll(10).key().equals("b0"), "actual cost");
        q.complete(2);
        check(q.poll(10).key().equals("b1"), "credit");
        q.complete(2);
        check(q.poll(10).key().equals("a0"), "rotation and FIFO");
        q.complete(1);
        FairQueue solo = new FairQueue(3, 4);
        for (int i = 0; i < 3; i++) solo.offer(new Work("k" + i, "a", NORMAL, 3));
        for (int i = 0; i < 3; i++) {
            check(solo.poll(3) != null, "solo refill");
            solo.complete(3);
        }
    }

    private static void staleDebt() {
        FairQueue q = new FairQueue(3, 4);
        q.offer(new Work("stall", "a", NORMAL, 1, Work.Kind.READ));
        q.offer(new Work("next", "a", NORMAL, 1, Work.Kind.READ));
        q.offer(new Work("other", "b", NORMAL, 1));
        check(q.poll(4).key().equals("stall"), "stall dispatched");
        q.complete(1_000_000);
        check(q.poll(4).key().equals("other"), "other player progresses");
        q.complete(1);
        for (int i = 0; i < 40; i++) {
            check(q.poll(4) == null, "fresh cost still blocks oversized read");
            q.advanceTick();
        }
        Work next = q.poll(4);
        check(next != null && next.key().equals("next"), "stale debt blocked recovered player");
        q.complete(1);
    }

    private static void sides() {
        var policy = ServerPolicy.parse(List.of("preset=performance", "feature.goals=false", "priority=cpu"));
        check(policy.enabled().contains("walk") && !policy.enabled().contains("goals")
                && policy.mixedLimit() == 8, "server overrides");
        check(!policy.enabled().contains("candidates") && policy.candidateMinimum() == 64
                && policy.leafBudget() == 8 && !policy.singleRecipes() && policy.terrainMiB() == 0, "batch defaults");
        check(ServerPolicy.parse(List.of("preset=aggressive")).enabled().contains("candidates"), "dense preset");
        check(ServerPolicy.parse(List.of("feature.candidates=true", "candidates.minimum=32",
                "network.terrain=true", "network.mib=8")).terrainMiB() == 8, "explicit transport");
        check(ServerPolicy.parse(List.of("network.auto=true", "network.initialMiB=4")).network().initialMiB() == 4
                && ServerPolicy.parse(List.of("network.mib=1")).network().initialMiB() == 1, "history start");
        check(ServerPolicy.parse(List.of("preset=full")).network().sendLimit() == 0
                && ServerPolicy.parse(List.of("network.sendLimit=64")).network().sendLimit() == 64,
                "optional chunk send limit");
        var optimized = ServerPolicy.parse(List.of("preset=optimized"));
        var profileFeatures = new java.util.HashSet<>(ServerPolicy.FEATURES);
        profileFeatures.removeAll(List.of("selection", "loads", "pacing"));
        check(optimized.enabled().equals(profileFeatures) && optimized.items().water() && optimized.items().cellCache()
                && optimized.items().flowCache() && !optimized.items().sleep() && optimized.terrain().fluidPositions()
                && optimized.terrain().distance() && optimized.crops() && optimized.mobs().memories()
                && !optimized.revisit() && !optimized.sharePackets() && !optimized.machines().local(), "optimized profile");
        var overrides = ServerPolicy.parse(List.of("preset=optimized", "feature.items=false", "items.flow=false",
                "feature.pacing=true", "leaves.distance=false"));
        check(!overrides.enabled().contains("items") && !overrides.items().flowCache()
                && overrides.enabled().contains("pacing") && !overrides.terrain().distance(), "profile overrides");
        var defaults = ServerPolicy.parse(List.of());
        check(!defaults.machines().detach() && !defaults.terrain().distance() && !defaults.terrain().spread()
                && defaults.items().minimum() == 1, "default dispatch");
        var burst = new com.oz_coden.dust.server.LeafBurst();
        for (int i = 0; i < 2706; i++) check(burst.delay(90, 384) == i / 384, "leaf batch");
        for (int t = 91; t <= 98; t++) for (int i = 0; i < 400; i++) {
            check(burst.delay(t, 384) == 0, "leaf starvation");
        }
        check(burst.delay(99, 1) == 0 && burst.delay(99, 1) == 1, "leaf window reset");
        check(!defaults.decor().mapAuto() && defaults.decor().mapWake() && !defaults.machines().crafter() && !defaults.machines().shulker(), "device defaults");
        var cadence = new MapCadence();
        var token = new MapCadence.Revision();
        var updated = new MapCadence.Revision();
        check(cadence.due(12, 4, 3, token) && !cadence.due(12, 4, 3, token)
                && cadence.due(12, 4, 3, updated) && !cadence.due(12, 4, 3, updated)
                && cadence.due(12, 4, 3, updated), "Color wake preserves cadence");
        check(ServerPolicy.parse(List.of("decor.mapAuto=true")).decor().mapAuto(), "automatic map mode");
        for (int every = 2; every <= 6; every++) {
            var adaptive = new MapCadence();
            var scheduled = new MapCadence();
            MapCadence.Revision color = null;
            int normal = 0;
            for (int i = 0; i < 40; i++) {
                boolean changed = i <= 3 || i == 6 || i == 22;
                if (changed) color = new MapCadence.Revision();
                boolean bypass = adaptive.normal(12, every, 3);
                if (bypass) normal++;
                boolean actual = bypass || adaptive.adaptive(12, every, 3, color);
                boolean expected = scheduled.due(12, every, 3) || changed;
                check(!expected || actual, "Adaptive color or periodic update lost");
                check(bypass == (i >= 4 && i < 12), "Bounded normal window");
                if (i > 12) check(actual == expected, "Adaptive map did not settle");
            }
            check(normal == 8, "Normal polling window");
            for (int i = 0; i < 4; i++) adaptive.adaptive(12, every, 3, new MapCadence.Revision());
            check(!adaptive.normal(13, every, 3) && adaptive.adaptive(13, every, 3, color), "New map");
        }
        var shared = new MapCadence.Revision();
        var first = new MapCadence();
        var second = new MapCadence();
        check(first.due(17, 6, 5, shared) && second.due(17, 6, 5, shared), "new trackers");
        check(!first.due(17, 6, 5, shared), "unchanged map");
        shared.changed();
        shared.changed();
        check(first.due(17, 6, 5, shared) && !first.due(17, 6, 5, shared)
                && second.due(17, 6, 5, shared), "independent dirty revisions");
        check(first.due(17, 6, 5, new MapCadence.Revision()), "same ID replacement");
        check(ServerPolicy.parse(List.of()).enabled().isEmpty(), "vanilla defaults");
        for (var invalid : List.of(List.of("sleep.local=true"),
                List.of("sleep.events=true", "sleep.local=true", "sleep.detach=true"),
                List.of("network.initialMiB=0"),
                List.of("network.sendLimit=-1"), List.of("network.sendLimit=65"),
                List.of("network.mib=2", "network.initialMiB=3"), List.of("feature.unknown=true"), List.of("hopper.amount=0"),
                List.of("priority=cpu", "priority=memory"))) {
            try {
                ServerPolicy.parse(invalid);
                throw new AssertionError("invalid policy accepted");
            } catch (IllegalArgumentException expected) {
                check(policy.mixedLimit() == 8, "immutable policy");
            }
        }
        for (int period = 1; period <= 20; period++) {
            int due = 0;
            for (long tick = 0; tick < period; tick++) {
                if (ServerCadence.due(tick + 47, period)) due++;
            }
            check(due == 1, "one scheduled tick per period");
            check(!ServerCadence.waiting(0, period) && !ServerCadence.waiting(period, period)
                    && ServerCadence.waiting(1, period) == (period > 1), "hopper interval change");
        }
        var window = new ReuseWindow();
        check(window.tryReuse() && window.keepAfterMiss(), "retain first encoding");
        window.hit();
        check(window.keepAfterMiss() && !window.keepAfterMiss(), "hit breaks miss streak");
        for (int i = 0; i < 8; i++) check(!window.tryReuse(), "busy stream");
        check(window.tryReuse() && window.keepAfterMiss(), "recovery");

        var plan = BatchPlan.scenes(false);
        check(plan.size() == 34 && BatchPlan.scenes(true).size() == 36, "optional map");
        for (int i = 0; i < plan.size() / 2; i++) {
            var a = plan.get(i);
            var b = plan.get(plan.size() - 1 - i);
            check(a.pass() == 1 && b.pass() == 2 && a.kind() == b.kind()
                    && a.distance() == b.distance() && a.reduced() == b.reduced(), "balanced order");
        }
        check(!DetailPolicy.hide(true, 300)
                && !DetailPolicy.hide(false, 256) && DetailPolicy.hide(false, 257), "detail guard");
        var fast = BatchPlan.batch5();
        check(fast.size() == 18 && fast.size() * 3 < 60, "short batch");
        for (int i = 0; i < fast.size() / 2; i++) {
            var a = fast.get(i);
            var b = fast.get(fast.size() - 1 - i);
            check(a.pass() == 1 && b.pass() == 2 && a.kind() == b.kind()
                    && a.distance() == b.distance() && a.mode() == b.mode(), "paired client modes");
        }
        check(DetailPolicy.outline(Outline.NEAR, true, false, 36) == Outline.VANILLA
                && DetailPolicy.outline(Outline.NEAR, true, false, 37) == Outline.SHADOW, "near threshold");
        check(DetailPolicy.outline(Outline.AUTO, true, false, 36) == Outline.VANILLA
                && DetailPolicy.outline(Outline.AUTO, true, false, 81) == Outline.SHADOW
                && DetailPolicy.outline(Outline.AUTO, true, false, 82) == Outline.PLAIN, "auto threshold");
        for (var style : Outline.values()) {
            check(DetailPolicy.outline(style, true, true, 100) == Outline.VANILLA
                    && DetailPolicy.outline(style, false, false, 100) == Outline.VANILLA, "scope and distance");
        }
        check(DetailPolicy.shadow(true, true, false) && !DetailPolicy.shadow(true, true, true)
                && !DetailPolicy.shadow(true, false, false) && !DetailPolicy.shadow(false, true, false),
                "glow contrast");
        var samples = new FrameSamples();
        for (int i = 100; i > 0; i--) samples.record(i, i * 2);
        check(samples.percentile(false, 95) == 95 && samples.percentile(true, 50) == 100, "frame ranks");
        samples.clear();
        samples.record(3, 1);
        check(samples.size() == 1 && samples.percentile(false, 99) == 3, "scene reset");
    }

    private static void occlusion() {
        for (boolean map : new boolean[]{false, true}) {
            var scenes = BatchPlan.batch6(map);
            check(scenes.size() == (map ? 30 : 24), "batch 6 length");
            int maps = 0;
            for (int i = 0; i < scenes.size() / 2; i++) {
                var a = scenes.get(i);
                var b = scenes.get(scenes.size() - 1 - i);
                if (a.kind() == BatchPlan.Kind.MAP) maps++;
                check(a.pass() == 1 && b.pass() == 2 && a.distance() == 10 && b.distance() == 10
                        && a.kind() == b.kind() && a.mode() == b.mode(), "paired occlusion scenes");
            }
            check(maps == (map ? 3 : 0), "map control and wall pair");
        }
        check(!WallProjection.covered(0, 0, 0, 5, false)
                && !WallProjection.covered(0, Double.NaN, 0, 0, false), "invalid projection");
        for (double x : new double[]{-0.2, 0, 0.5, 1.2}) {
            for (double y : new double[]{-0.2, 0.5, 1.2}) {
                for (double z : new double[]{-0.7, 0.0, 0.7}) {
                    int removed = 0;
                    for (int i = 0; i < 60; i++) {
                        check(WallProjection.covered(i, x, y, z, false), "solid wall covers fixture");
                        boolean half = WallProjection.covered(i, x, y, z, true);
                        if (half) removed++;
                        // Independent corner rays to the front plane. No exposed corner may be dropped.
                        for (double depth : new double[]{9, 12}) {
                            for (int edge = 0; edge <= 1; edge++) {
                                double u = (x * (depth - 5) + (i % 10 - 5 + edge) * (5 - z)) / (depth - z);
                                double v = (y * (depth - 5) + (i / 10 - 3 + edge) * (5 - z)) / (depth - z);
                                check(Math.abs(u) < 4 && Math.abs(v) < 3 && (!half || u < 0), "exposed corner");
                            }
                        }
                    }
                    check(removed > 0 && removed < 60, "partial coverage");
                }
            }
        }
        check(!WallProjection.covered(4, 0, 0, 0, true)
                && WallProjection.covered(3, 0, 0, 0, true), "keep touching edge");
    }

    private static void targetScans() {
        var first = new String("a");
        var second = new String("a");
        var pair = List.of(first, second);
        var scan = TargetCursor.create(pair);
        check(scan != null && scan.matches(pair) && !scan.matches(List.of(first, second)), "list identity");
        check(scan.next() == first, "first target");
        var inner = TargetCursor.create(pair);
        check(inner != scan && inner.next() == first && scan.next() == second, "nested targets");
        check(inner.rewind().next() == first, "early exit");
        check(scan.sameOrder(pair.iterator()) && !scan.hasNext(), "target exhaustion");
        check(!scan.sameOrder(List.of(second, first).iterator()), "identity order");
        check(!scan.sameOrder(List.of(first).iterator()), "truncated order");
        check(TargetCursor.create(new java.util.ArrayList<>(pair)) == null, "custom iterator fallback");
        for (var list : List.of(List.<String>of(), List.of(first), pair, List.of(second, first, first))) {
            var cursor = TargetCursor.create(list);
            if (cursor == null) continue;
            check(cursor.sameOrder(list.iterator()), "target order");
            try {
                cursor.next();
                throw new AssertionError("exhausted iterator");
            } catch (java.util.NoSuchElementException expected) {
                check(!cursor.hasNext(), "end of targets");
            }
        }
    }

    private static void serverFeatures() {
        var compatible = java.util.Set.of("goals", "slots");
        var balanced = new java.util.HashSet<>(compatible);
        balanced.addAll(List.of("selection", "ranges", "loads", "uniform", "paths"));
        var performance = new java.util.HashSet<>(balanced);
        performance.addAll(List.of("noise", "blend", "biomes", "palettes", "walk"));
        var aggressive = new java.util.HashSet<>(performance);
        aggressive.add("candidates");
        var presets = java.util.Map.of("vanilla", java.util.Set.<String>of(), "bulk", java.util.Set.<String>of(),
                "compatible", compatible, "balanced", balanced, "performance", performance, "aggressive", aggressive);
        presets.forEach((name, expected) -> {
            String preset = "preset=" + name;
            check(ServerPolicy.parse(List.of(preset)).enabled().equals(expected), name);
            for (var feature : ServerFeature.values()) {
                var toggled = new java.util.HashSet<>(expected);
                boolean enable = !toggled.remove(feature.id());
                if (enable) toggled.add(feature.id());
                String override = feature.key() + "=" + enable;
                check(ServerPolicy.parse(List.of(override, preset)).enabled().equals(toggled), name + override);
                check(ServerPolicy.parse(List.of(preset, override)).enabled().equals(toggled), override + name);
            }
        });
        var trial = new FeatureTrial("calls", "matches");
        trial.start(ServerFeature.Mode.VERIFY);
        var previous = trial.active();
        trial.clear();
        previous.mismatch();
        check(trial.active().verifying() && trial.active().mismatches() == 0, "stale mismatch");
        trial.active().mismatch();
        check(trial.active() == null && trial.modeName().equals("failed"), "verification failure");
        trial.clear();
        check(trial.active() == null && trial.modeName().equals("off"), "counter reset must not rearm");
    }

    public static void main(String[] args) {
        targetScans();
        serverFeatures();
        TrackingCheck.run();
        var gridOnly = ServerPolicy.parse(List.of("recipes.grid=true"));
        if (!gridOnly.gridRecipes() || gridOnly.singleRecipes()
                || ServerPolicy.parse(List.of("recipes.single=true")).gridRecipes()) {
            throw new AssertionError("independent recipe switches");
        }
        occlusion();
        OcclusionChecks.run();
        sides();
        terrainReplay();
        budget();
        AdaptiveChecks.run();
        EagerSaveChecks.run();
        ServerChecks.run();
        WindowChecks.run();
        ChunkActivityChecks.run();
        TimingChecks.run();
        TraceChecks.run();
        EmptyChunkDispatchChecks.run();
        RangeResultsChecks.run();
        BiomeCellChecks.run();
        sharing();
        rotation();
        staleDebt();
        Replay.Result r = Replay.run();
        check(r.equals(Replay.run()), "determinism");
        check(r.completed() == 1600 && r.workNanos() == 3_200_000_000L, "accounting");
        check(r.worstBaseWaitTicks() <= 2, "base delay");
        check(r.backlog() <= 322 && r.drainTicks() <= 64, "drain regression");
        System.out.println("Scheduler checks passed");
    }
}
