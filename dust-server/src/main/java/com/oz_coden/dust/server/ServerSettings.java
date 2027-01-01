package com.oz_coden.dust.server;

import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/** Consumes one flat configuration. Only a complete, validated policy leaves this parser. */
final class ServerSettings {
    private final Map<String, String> settings = new HashMap<>();
    private final String preset;
    private final String priority;
    private final boolean full;
    private final boolean optimized;
    private final boolean bulk;
    private final boolean aggressive;
    private final boolean memory;
    private final boolean cpu;

    ServerSettings(List<String> lines) {
        for (String line : lines) {
            String text = line.strip();
            if (text.isEmpty() || text.startsWith("#")) continue;
            int eq = text.indexOf('=');
            if (eq < 1) throw new IllegalArgumentException("Expected key=value");
            String key = text.substring(0, eq).strip();
            if (settings.put(key, text.substring(eq + 1).strip()) != null) {
                throw new IllegalArgumentException("Repeated key " + key);
            }
        }
        preset = choice("preset", "vanilla", "compatible", "balanced", "performance", "aggressive", "bulk", "full", "optimized");
        full = preset.equals("full");
        optimized = full || preset.equals("optimized");
        priority = choice("priority", "balanced", "memory", "cpu");
        bulk = preset.equals("bulk");
        aggressive = preset.equals("aggressive");
        memory = priority.equals("memory");
        cpu = priority.equals("cpu");
    }

    ServerPolicy policy() {
        var result = new ServerPolicy(preset, priority, features(), hopper(), routing(), watching(),
                mobs(), decor(), experience(), drops(), items(), machines(), terrain(), packets(), network(), recipes());
        if (!settings.isEmpty()) throw new IllegalArgumentException("Unknown keys " + settings.keySet());
        return result;
    }

    private Set<String> features() {
        Set<String> features = new HashSet<>();
        for (var feature : ServerFeature.values()) {
            if (flag(feature.key(), feature.enabledByDefault(preset))) features.add(feature.id());
        }
        return features;
    }

    private ServerPolicy.Hopper hopper() {
        int batch = bulk ? 64 : 1;
        return new ServerPolicy.Hopper(
                number("hopper.interval", 8, 64),
                number("hopper.amount", batch, 64),
                number("hopper.idle", 1, 20),
                number("hopper.chestAmount", batch, 64),
                flag("hopper.wake", bulk),
                number("hopper.linkAmount", batch, 64),
                number("hopper.intake", batch, 64));
    }

    private ServerPolicy.Routing routing() {
        boolean virtual = flag("hopper.virtual", false);
        return new ServerPolicy.Routing(
                flag("hopper.route", bulk || virtual),
                flag("hopper.routeCache", false),
                flag("hopper.autoWatch", false),
                number("hopper.routeLimit", bulk ? 127 : 15, 127),
                flag("hopper.crossChunks", false),
                number("hopper.relayIdle", bulk ? 8 : 1, 64),
                virtual);
    }

    private ServerPolicy.Watching watching() {
        return new ServerPolicy.Watching(
                flag("hopper.sources", false),
                flag("hopper.full", false),
                flag("hopper.machines", false),
                flag("hopper.storageSleep", bulk));
    }

    private ServerPolicy.Mobs mobs() {
        return new ServerPolicy.Mobs(
                number("mob.passenger", 1, 20),
                number("mob.confined", 1, 20),
                number("mob.distant", 1, 20),
                number("mob.push", 1, 20),
                number("mob.range", 48, 256),
                number("mob.inactive", 1, 20),
                number("mob.repath", 20, 20, 100),
                flag("mob.memories", optimized));
    }

    private ServerPolicy.Decor decor() {
        return new ServerPolicy.Decor(
                number("decor.frames", 1, 20),
                number("decor.paintings", 1, 20),
                number("decor.stands", 1, 20),
                number("decor.mapEvery", 1, 6),
                flag("decor.mapWake", true),
                flag("decor.mapAuto", false));
    }

    private ServerPolicy.Experience experience() {
        return new ServerPolicy.Experience(
                flag("xp.group", aggressive),
                flag("xp.rest", false),
                flag("xp.combine", false),
                flag("xp.ground", false));
    }

    private ServerPolicy.Drops drops() {
        boolean autoIndex = flag("drops.autoIndex", false);
        return new ServerPolicy.Drops(
                flag("drops.filter", aggressive && !cpu),
                number("drops.range", aggressive ? 3 : 1, 6),
                flag("drops.adaptive", false),
                flag("drops.index", autoIndex),
                flag("drops.grid", autoIndex),
                autoIndex,
                flag("drops.pile", false),
                flag("drops.fit", false),
                number("drops.wetMerge", 1, 8));
    }

    private ServerPolicy.Items items() {
        return new ServerPolicy.Items(
                number("candidates.minimum", 64, 4096),
                flag("items.cells", optimized),
                flag("items.water", optimized),
                flag("items.flow", optimized),
                number("items.minimum", 1, 4096),
                flag("items.sleep", full));
    }

    private ServerPolicy.Machines machines() {
        boolean events = flag("sleep.events", full);
        boolean detach = flag("sleep.detach", false);
        var machines = new ServerPolicy.Machines(
                flag("sleep.furnace", full),
                flag("sleep.brewing", full),
                flag("sleep.crafter", full),
                flag("sleep.shulker", full),
                events, detach, flag("sleep.local", full && events && !detach));
        if (machines.detach() && !machines.eventSleep()) {
            throw new IllegalArgumentException("sleep.detach requires sleep.events");
        }
        if (machines.local() && (!machines.eventSleep() || machines.detach())) {
            throw new IllegalArgumentException("sleep.local requires sleep.events and is incompatible with sleep.detach");
        }
        return machines;
    }

    private ServerPolicy.Terrain terrain() {
        return new ServerPolicy.Terrain(
                flag("chunk.revisit", aggressive || full),
                flag("crop.speed", optimized),
                flag("leaves.fast", false),
                number("leaves.perTick", 8, 1024),
                flag("leaves.distance", optimized),
                flag("leaves.spread", false),
                number("leaves.batch", 384, 4096),
                flag("fluids.positions", optimized));
    }

    private ServerPolicy.Packets packets() {
        return new ServerPolicy.Packets(
                flag("cache.share", full || aggressive && !cpu),
                number("cache.entries", memory ? 32 : cpu ? 128 : 64, 512),
                number("cache.kib", memory ? 2048 : cpu ? 16384 : 8192, 65536),
                flag("cache.sample", true),
                flag("cache.sections", false));
    }

    private ServerPolicy.Network network() {
        boolean automatic = flag("network.auto", false);
        int terrainMiB = number("network.mib", automatic && !memory ? 8 : 4, 16);
        return new ServerPolicy.Network(
                flag("network.terrain", false) ? terrainMiB : 0,
                automatic,
                number("network.initialMiB", Math.min(2, terrainMiB), terrainMiB),
                number("network.sendLimit", 0, 0, 64));
    }

    private ServerPolicy.Recipes recipes() {
        return new ServerPolicy.Recipes(
                flag("recipes.single", full),
                flag("recipes.grid", full),
                flag("recipes.cooking", full));
    }

    private boolean flag(String key, boolean fallback) {
        return Boolean.parseBoolean(choice(key, Boolean.toString(fallback), "true", "false"));
    }

    private String choice(String key, String fallback, String... choices) {
        String value = settings.remove(key);
        if (value == null || value.equals(fallback)) return fallback;
        for (String option : choices) if (value.equals(option)) return value;
        throw new IllegalArgumentException("Invalid " + key);
    }

    private int number(String key, int fallback, int max) {
        return number(key, fallback, 1, max);
    }

    private int number(String key, int fallback, int min, int max) {
        String value = settings.remove(key);
        if (value == null) return fallback;
        int n;
        try {
            n = Integer.parseInt(value);
        } catch (NumberFormatException error) {
            throw new IllegalArgumentException("Expected an integer for " + key, error);
        }
        if (n < min || n > max) throw new IllegalArgumentException(key + " must be in " + min + ".." + max);
        return n;
    }
}
