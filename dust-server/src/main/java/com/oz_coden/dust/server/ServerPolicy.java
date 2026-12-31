package com.oz_coden.dust.server;

import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/** Immutable server-thread policy. Validate the entire file before changing any switch. */
public record ServerPolicy(String preset, String priority, Set<String> enabled, Hopper hopper, Routing routing,
                           Watching watching, Mobs mobs, Decor decor, Experience experience, Drops drops,
                           Items items, Machines machines, Terrain terrain, Packets packets, Network network,
                           Recipes recipes) {
    public record Hopper(int interval, int amount, int idle, int chestAmount, boolean wake, int linkAmount,
            int intake) {}
    public record Routing(boolean route, boolean routeCache, boolean autoWatch, int routeLimit,
            boolean crossChunks, int relayIdle, boolean virtualRoute) {}
    public record Watching(boolean watchSources, boolean watchFull, boolean watchMachines,
            boolean storageSleep) {}
    public record Mobs(int passenger, int confined, int distant, int push, int range, int inactive, int repath,
            boolean memories) {}
    public record Decor(int frames, int paintings, int stands, int mapEvery, boolean mapWake, boolean mapAuto) {}
    public record Experience(boolean xpGroup, boolean restOrbs, boolean combineXp, boolean groundXp) {}
    public record Drops(boolean dropFilter, int dropRange, boolean adaptiveDrops, boolean indexDrops,
            boolean gridDrops, boolean autoIndex, boolean pileDrops, boolean fitDrops, int wetMerge) {}
    public record Items(int candidateMinimum, boolean cellCache, boolean water, boolean flowCache, int minimum) {}
    public record Machines(boolean furnace, boolean brewing, boolean crafter, boolean shulker,
            boolean eventSleep, boolean detach) {}
    public record Terrain(boolean revisit, boolean crops, boolean fastLeaves, int leafBudget, boolean distance,
            boolean spread, int batchSize) {}
    public record Packets(boolean sharePackets, int packetEntries, int packetKiB, boolean samplePackets,
            boolean sectionSharing) {}
    public record Network(int terrainMiB, boolean automaticHistory, int initialMiB) {}
    public record Recipes(boolean singleRecipes, boolean gridRecipes, boolean cooking) {}

    public static final Set<String> FEATURES = Set.of(
            "selection", "loads", "biomes", "noise", "palettes", "blend",
            "ranges", "paths", "uniform", "pacing", "goals", "contacts",
            "collisions", "items", "candidates", "slots", "walk");

    public ServerPolicy {
        enabled = Set.copyOf(enabled);
    }

    // Keep the original flat accessors for existing adapters. New code consumes the domain records.
    public int interval() { return hopper.interval(); }
    public int amount() { return hopper.amount(); }
    public int idle() { return hopper.idle(); }
    public int passenger() { return mobs.passenger(); }
    public int confined() { return mobs.confined(); }
    public boolean crops() { return terrain.crops(); }
    public int chestAmount() { return hopper.chestAmount(); }
    public boolean wake() { return hopper.wake(); }
    public int distant() { return mobs.distant(); }
    public int push() { return mobs.push(); }
    public int frames() { return decor.frames(); }
    public int paintings() { return decor.paintings(); }
    public int stands() { return decor.stands(); }
    public boolean revisit() { return terrain.revisit(); }
    public boolean xpGroup() { return experience.xpGroup(); }
    public boolean dropFilter() { return drops.dropFilter(); }
    public int dropRange() { return drops.dropRange(); }
    public boolean sharePackets() { return packets.sharePackets(); }
    public int packetEntries() { return packets.packetEntries(); }
    public int packetKiB() { return packets.packetKiB(); }
    public boolean adaptiveDrops() { return drops.adaptiveDrops(); }
    public boolean restOrbs() { return experience.restOrbs(); }
    public boolean samplePackets() { return packets.samplePackets(); }
    public boolean watchSources() { return watching.watchSources(); }
    public boolean watchFull() { return watching.watchFull(); }
    public boolean watchMachines() { return watching.watchMachines(); }
    public boolean combineXp() { return experience.combineXp(); }
    public int linkAmount() { return hopper.linkAmount(); }
    public int intake() { return hopper.intake(); }
    public boolean route() { return routing.route(); }
    public boolean routeCache() { return routing.routeCache(); }
    public boolean autoWatch() { return routing.autoWatch(); }
    public boolean indexDrops() { return drops.indexDrops(); }
    public boolean gridDrops() { return drops.gridDrops(); }
    public boolean sectionSharing() { return packets.sectionSharing(); }
    public boolean groundXp() { return experience.groundXp(); }
    public int routeLimit() { return routing.routeLimit(); }
    public boolean crossChunks() { return routing.crossChunks(); }
    public int relayIdle() { return routing.relayIdle(); }
    public boolean storageSleep() { return watching.storageSleep(); }
    public boolean autoIndex() { return drops.autoIndex(); }
    public boolean pileDrops() { return drops.pileDrops(); }
    public boolean fitDrops() { return drops.fitDrops(); }
    public boolean virtualRoute() { return routing.virtualRoute(); }
    public int mapEvery() { return decor.mapEvery(); }
    public boolean fastLeaves() { return terrain.fastLeaves(); }
    public int leafBudget() { return terrain.leafBudget(); }
    public int candidateMinimum() { return items.candidateMinimum(); }
    public boolean singleRecipes() { return recipes.singleRecipes(); }
    public boolean gridRecipes() { return recipes.gridRecipes(); }
    public int terrainMiB() { return network.terrainMiB(); }

    public int mixedLimit() {
        return switch (priority) {
            case "memory" -> 0;
            case "cpu" -> 8;
            default -> 4;
        };
    }

    /** The configured radius is a hard maximum. Never expand sparse pairs. */
    public int effectiveRange(int neighbours) {
        if (!adaptiveDrops() || neighbours >= 12) return dropRange();
        return neighbours < 4 ? 1 : Math.min(3, dropRange());
    }

    public enum Search { SCAN, TYPE, GRID, BOTH }

    /** Automatic selection only uses permitted indexes. Avoid allocating both at once. */
    public Search search(int size, boolean diverse, int occupied) {
        if (!autoIndex()) return indexDrops() ? (gridDrops() ? Search.BOTH : Search.TYPE)
                : gridDrops() ? Search.GRID : Search.SCAN;
        int minimum = switch (priority) {
            case "memory" -> 128;
            case "cpu" -> 32;
            default -> 64;
        };
        if (size < minimum) return Search.SCAN;
        if (diverse && indexDrops()) return Search.TYPE;
        if (gridDrops() && occupied >= 4 && size >= minimum * 2) return Search.GRID;
        return Search.SCAN;
    }

    public String describe() {
        return "Dust | preset=" + preset + " priority=" + priority
                + " hopper=" + interval() + "x" + amount() + " idle=" + idle()
                + " passenger=" + passenger() + " confined=" + confined() + " crops=" + crops()
                + " chestAmount=" + chestAmount() + " wake=" + wake()
                + " distant=" + distant() + " push=" + push()
                + " frames=" + frames() + " paintings=" + paintings()
                + " stands=" + stands() + " revisit=" + revisit() + " xpGroup=" + xpGroup()
                + " drops=" + dropRange() + "x filter=" + dropFilter() + " dedup=" + sharePackets()
                + " adaptiveDrops=" + adaptiveDrops() + " xpRest=" + restOrbs() + " sample=" + samplePackets()
                + " sources=" + watchSources() + " full=" + watchFull() + " machines=" + watchMachines() + " combineXp=" + combineXp()
                + " link=" + linkAmount() + " intake=" + intake() + " route=" + route() + " routeCache=" + routeCache()
                + " autoWatch=" + autoWatch() + " index=" + indexDrops() + " grid=" + gridDrops()
                + " sections=" + sectionSharing() + " groundXp=" + groundXp()
                + " routeLimit=" + routeLimit() + " crossChunks=" + crossChunks() + " relayIdle=" + relayIdle()
                + " storageSleep=" + storageSleep() + " autoIndex=" + autoIndex()
                + " pile=" + pileDrops() + " fit=" + fitDrops() + " virtual=" + virtualRoute()
                + " mapEvery=" + mapEvery() + " fastLeaves=" + fastLeaves()
                + " leafBudget=" + leafBudget() + " candidateMin=" + candidateMinimum()
                + " singleRecipes=" + singleRecipes() + " gridRecipes=" + gridRecipes() + " terrainMiB=" + terrainMiB()
                + " " + items + " " + machines + " " + mobs + " " + decor
                + " " + terrain + " " + network + " " + recipes + " " + drops + " limits=" + packetEntries() + "/" + packetKiB() + "KiB";
    }

    public static ServerPolicy parse(List<String> lines) {
        Map<String, String> settings = new HashMap<>();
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
        String preset = choice(settings, "preset", "vanilla", "compatible", "balanced", "performance", "aggressive", "bulk");
        boolean bulk = preset.equals("bulk");
        int batch = bulk ? 64 : 1;
        boolean virtual = flag(settings, "hopper.virtual", false);
        boolean autoIndex = flag(settings, "drops.autoIndex", false);
        boolean aggressive = preset.equals("aggressive");
        String priority = choice(settings, "priority", "balanced", "memory", "cpu");
        Set<String> features = new HashSet<>();
        if (!bulk && !preset.equals("vanilla")) features.addAll(List.of("slots", "goals"));
        if (aggressive) features.add("candidates");
        if (preset.equals("balanced") || preset.equals("performance") || aggressive) {
            features.addAll(List.of("selection", "ranges", "loads", "uniform", "paths"));
        }
        if (preset.equals("performance") || aggressive) {
            features.addAll(List.of("noise", "blend", "biomes", "palettes", "walk"));
        }
        for (String name : FEATURES) {
            if (flag(settings, "feature." + name, features.contains(name))) features.add(name);
            else features.remove(name);
        }
        boolean memory = priority.equals("memory");
        boolean cpu = priority.equals("cpu");
        boolean automatic = flag(settings, "network.auto", false);
        int terrainMiB = number(settings, "network.mib", automatic && !memory ? 8 : 4, 16);
        var hopper = new Hopper(
                number(settings, "hopper.interval", 8, 64),
                number(settings, "hopper.amount", batch, 64),
                number(settings, "hopper.idle", 1, 20),
                number(settings, "hopper.chestAmount", batch, 64),
                flag(settings, "hopper.wake", bulk),
                number(settings, "hopper.linkAmount", batch, 64),
                number(settings, "hopper.intake", batch, 64));
        var routing = new Routing(
                flag(settings, "hopper.route", bulk || virtual),
                flag(settings, "hopper.routeCache", false),
                flag(settings, "hopper.autoWatch", false),
                number(settings, "hopper.routeLimit", bulk ? 127 : 15, 127),
                flag(settings, "hopper.crossChunks", false),
                number(settings, "hopper.relayIdle", bulk ? 8 : 1, 64),
                virtual);
        var watching = new Watching(
                flag(settings, "hopper.sources", false),
                flag(settings, "hopper.full", false),
                flag(settings, "hopper.machines", false),
                flag(settings, "hopper.storageSleep", bulk));
        var mobs = new Mobs(
                number(settings, "mob.passenger", 1, 20),
                number(settings, "mob.confined", 1, 20),
                number(settings, "mob.distant", 1, 20),
                number(settings, "mob.push", 1, 20),
                number(settings, "mob.range", 48, 256),
                number(settings, "mob.inactive", 1, 20),
                number(settings, "mob.repath", 20, 100),
                flag(settings, "mob.memories", false));
        var decor = new Decor(
                number(settings, "decor.frames", 1, 20),
                number(settings, "decor.paintings", 1, 20),
                number(settings, "decor.stands", 1, 20),
                number(settings, "decor.mapEvery", 1, 6),
                flag(settings, "decor.mapWake", true),
                flag(settings, "decor.mapAuto", false));
        var experience = new Experience(
                flag(settings, "xp.group", aggressive),
                flag(settings, "xp.rest", false),
                flag(settings, "xp.combine", false),
                flag(settings, "xp.ground", false));
        var drops = new Drops(
                flag(settings, "drops.filter", aggressive && !cpu),
                number(settings, "drops.range", aggressive ? 3 : 1, 6),
                flag(settings, "drops.adaptive", false),
                flag(settings, "drops.index", autoIndex),
                flag(settings, "drops.grid", autoIndex),
                autoIndex,
                flag(settings, "drops.pile", false),
                flag(settings, "drops.fit", false),
                number(settings, "drops.wetMerge", 1, 8));
        var items = new Items(
                number(settings, "candidates.minimum", 64, 4096),
                flag(settings, "items.cells", false),
                flag(settings, "items.water", false),
                flag(settings, "items.flow", false),
                number(settings, "items.minimum", 1, 4096));
        var machines = new Machines(
                flag(settings, "sleep.furnace", false),
                flag(settings, "sleep.brewing", false),
                flag(settings, "sleep.crafter", false),
                flag(settings, "sleep.shulker", false),
                flag(settings, "sleep.events", false),
                flag(settings, "sleep.detach", false));
        var terrain = new Terrain(
                flag(settings, "chunk.revisit", aggressive),
                flag(settings, "crop.speed", false),
                flag(settings, "leaves.fast", false),
                number(settings, "leaves.perTick", 8, 1024),
                flag(settings, "leaves.distance", false),
                flag(settings, "leaves.spread", false),
                number(settings, "leaves.batch", 384, 4096));
        var packets = new Packets(
                flag(settings, "cache.share", aggressive && !cpu),
                number(settings, "cache.entries", memory ? 32 : cpu ? 128 : 64, 512),
                number(settings, "cache.kib", memory ? 2048 : cpu ? 16384 : 8192, 65536),
                flag(settings, "cache.sample", true),
                flag(settings, "cache.sections", false));
        var network = new Network(
                flag(settings, "network.terrain", false) ? terrainMiB : 0,
                automatic,
                number(settings, "network.initialMiB", Math.min(2, terrainMiB), terrainMiB));
        var recipes = new Recipes(
                flag(settings, "recipes.single", false),
                flag(settings, "recipes.grid", false),
                flag(settings, "recipes.cooking", false));
        if (mobs.repath() < 20) throw new IllegalArgumentException("mob.repath must be in 20..100");
        if (machines.detach() && !machines.eventSleep()) {
            throw new IllegalArgumentException("sleep.detach requires sleep.events");
        }
        var result = new ServerPolicy(preset, priority, features, hopper, routing, watching, mobs, decor,
                experience, drops, items, machines, terrain, packets, network, recipes);
        if (!settings.isEmpty()) throw new IllegalArgumentException("Unknown keys " + settings.keySet());
        return result;
    }

    private static boolean flag(Map<String, String> map, String key, boolean fallback) {
        return Boolean.parseBoolean(choice(map, key, Boolean.toString(fallback), "true", "false"));
    }

    private static String choice(Map<String, String> map, String key, String fallback, String... choices) {
        String value = map.remove(key);
        if (value == null || value.equals(fallback)) return fallback;
        for (String option : choices) if (value.equals(option)) return value;
        throw new IllegalArgumentException("Invalid " + key);
    }

    private static int number(Map<String, String> map, String key, int fallback, int max) {
        String value = map.remove(key);
        if (value == null) return fallback;
        int n = Integer.parseInt(value);
        if (n < 1 || n > max) throw new IllegalArgumentException(key + " must be in 1.." + max);
        return n;
    }
}
