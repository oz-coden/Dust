package com.oz_coden.dust.fabric;

import com.google.gson.Gson;
import com.oz_coden.dust.server.FeatureTrial;
import com.oz_coden.dust.server.ServerFeature;
import java.io.IOException;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.Collections;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.function.UnaryOperator;

/** Validate startup selection against the actual Fabric manifests, without loading client classes. */
final class HookChecks {
    private HookChecks() {}

    private static void check(boolean ok, String name) {
        if (!ok) throw new AssertionError(name);
    }

    private record Manifest(List<String> client, List<String> server) {}

    private static Set<String> manifest(boolean client) {
        String file = client ? "/oz_coden_dust.client.mixins.json" : "/oz_coden_dust.mixins.json";
        try (var in = new InputStreamReader(HookChecks.class.getResourceAsStream(file), StandardCharsets.UTF_8)) {
            var manifest = new Gson().fromJson(in, Manifest.class);
            var hooks = client ? manifest.client() : manifest.server();
            Set<String> names = new HashSet<>();
            for (var hook : hooks) check(names.add(hook), "Duplicate in " + file);
            return names;
        } catch (IOException ex) {
            throw new AssertionError(file, ex);
        }
    }

    static void check(UnaryOperator<String> run) {
        var server = new HashSet<String>();
        var client = new HashSet<>(HookPlan.CLIENT_BASE);
        var full = HookPlan.parse(List.of());
        var bare = HookPlan.parse(List.of("server.mixins: false", "items: true"));
        var trim = HookPlan.parse(List.of("server.trim: true"));
        for (var group : HookPlan.GROUPS) {
            var key = group.key();
            var alone = HookPlan.parse(List.of("server.trim: true", key + ": true"));
            var excluded = HookPlan.parse(List.of(key + ": false"));
            check(full.available(key) && !excluded.available(key) && alone.available(key), key);
            check(bare.available(key) == group.client() && trim.available(key) == group.client(), key);
            check(!group.hooks().isEmpty(), key);
            for (var name : group.hooks()) {
                check((group.client() ? client : server).add(name), "Duplicate hook owner " + name);
                check(!alone.excluded().contains(name) && excluded.excluded().contains(name), name);
            }
        }
        check(server.equals(manifest(false)) && client.equals(manifest(true))
                && Collections.disjoint(server, client), "Unclassified or stale mixin");
        check(trim.excluded().equals(server), "Server trim left an unrequested hook");
        check(!bare.allows("com.oz_coden.dust.fabric.mixin.FutureMixin")
                && bare.allows("com.oz_coden.dust.fabric.client.mixin.VisibilityMixin"), "Wrong side");
        check(HookPlan.parse(List.of("hopper: false")).excluded().equals(
                Set.of("HopperMixin", "InventoryChangeMixin", "DoubleInventoryMixin")), "Hopper hooks");
        check(HookPlan.parse(List.of("revisit: false")).excluded().equals(Set.of("RevisitMixin")), "Shared stamp");
        checkSettingsFiles();
        checkDevices();
        checkCaches();
        for (var bad : List.of(List.of("server.trim: on"), List.of("unknown: true"),
                List.of("furnace: true", "furnace: false"), List.of("items: FALSE"))) {
            try {
                HookPlan.parse(bad);
                throw new AssertionError("Invalid hooks accepted " + bad);
            } catch (IllegalArgumentException expected) {
                // Rejected before mixin selection.
            }
        }
        check(run.apply("hooks").endsWith(" | unavailable="), "Unexpectedly missing hooks");
        for (var feature : ServerFeature.values()) {
            String name = feature.id();
            check(full.available(name) && !bare.available(name), "No group for " + name);
            for (var mode : feature.modes()) {
                var response = run.apply(name + " " + mode.label());
                check(response.startsWith("Dust | " + name + " " + mode.label() + " | "), response);
                check(run.apply("status").contains(" | " + name + "=" + mode.label()), response);
            }
            run.apply(name + " off");
        }
        run.apply("items verify");
        var stale = FeatureTrial.ITEMS.active();
        run.apply("items verify");
        stale.mismatch();
        check(run.apply("items").startsWith("Dust | items verify |"), "Stale sample stopped a new session");
        FeatureTrial.ITEMS.active().mismatch();
        check(run.apply("items").startsWith("Dust | items failed |")
                && run.apply("status").contains("items=failed"), "Failure hidden");
        run.apply("reset");
        check(FeatureTrial.ITEMS.active() == null && run.apply("items").startsWith("Dust | items off |"),
                "Reset rearmed a failed feature");
    }

    private static void checkSettingsFiles() {
        try {
            var dir = Files.createTempDirectory("dust-settings");
            var yaml = dir.resolve("dust.yml");
            var legacy = dir.resolve("dust.properties");
            try {
                check(ServerOptions.read(dir).equals(List.of("preset=optimized")), "No settings file");
                Files.writeString(yaml, "");
                check(ServerOptions.parse(ServerOptions.read(dir)).enabled().isEmpty(), "Empty YAML");
                Files.writeString(yaml, "feature.items: false\nfeature.paths: true\n");
                check(ServerOptions.parse(ServerOptions.read(dir)).enabled().equals(Set.of("paths")), "Partial YAML");
                Files.delete(yaml);
                Files.writeString(legacy, "feature.goals=true\n");
                check(ServerOptions.parse(ServerOptions.read(dir)).enabled().equals(Set.of("goals")), "Partial properties");
            } finally {
                Files.deleteIfExists(yaml);
                Files.deleteIfExists(legacy);
                Files.delete(dir);
            }
        } catch (IOException error) {
            throw new AssertionError(error);
        }
    }

    private static void checkDevices() {
        var devices = List.of("crafter", "brewing", "shulker", "furnace");
        for (int mask = 0; mask < 16; mask++) {
            var lines = new java.util.ArrayList<>(List.of("server.trim: true"));
            for (int i = 0; i < 4; i++) lines.add(devices.get(i) + ": " + ((mask & (1 << i)) != 0));
            var plan = HookPlan.parse(lines);
            check(plan.available("machines") == (mask != 0), "Dispatch support " + mask);
            for (int i = 0; i < 4; i++) {
                check(plan.available(devices.get(i)) == ((mask & (1 << i)) != 0), "Device selection " + mask);
            }
            lines.add("machines: false");
            check(devices.stream().noneMatch(HookPlan.parse(lines)::available), "Explicit exclusion lost");
        }
        var all = HookPlan.parse(List.of("server.trim: true", "machines: true", "crafter: false"));
        check(!all.available("crafter") && all.available("furnace") && all.available("brewing")
                && all.available("shulker"), "Device override");
    }

    private static void checkCaches() {
        for (int mask = 0; mask < 8; mask++) {
            boolean flow = (mask & 1) != 0, items = (mask & 2) != 0, revisit = (mask & 4) != 0;
            var lines = new java.util.ArrayList<>(List.of("server.trim: true", "items: " + items,
                    "revisit: " + revisit, "flow: " + flow));
            var plan = HookPlan.parse(lines);
            check(plan.available("items") == items && plan.available("flow") == flow
                    && plan.available("revisit") == revisit && plan.available("sectionStamp") == (mask != 0),
                    "Cache selection " + mask);
            lines.add("sectionStamp: false");
            var blocked = HookPlan.parse(lines);
            check(blocked.available("items") == items && !blocked.available("sectionStamp")
                    && !blocked.available("revisit") && !blocked.available("flow"), "Stamp exclusion " + mask);
            Collections.reverse(lines);
            check(blocked.equals(HookPlan.parse(lines)), "Order-dependent hooks");
        }
        var full = HookPlan.parse(List.of("sectionStamp: false"));
        check(full.available("items") && !full.available("flow") && !full.available("revisit"), "No-trim exclusion");
    }
}
