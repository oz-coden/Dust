package com.oz_coden.dust.server;

import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/** Immutable server-thread policy. Validate the entire file before changing any switch. */
public record ServerPolicy(String preset, String priority, Set<String> enabled, int interval, int amount,
                            int idle, int passenger, int confined, boolean crops, int chestAmount,
                            boolean wake, int distant, int push, int frames, int paintings, int stands,
                            boolean revisit, boolean xpGroup, boolean dropFilter, int dropRange,
                            boolean sharePackets, int packetEntries, int packetKiB, boolean adaptiveDrops,
                            boolean restOrbs, boolean samplePackets, boolean watchSources,
                            boolean watchFull, boolean watchMachines, boolean combineXp,
                            int linkAmount, int intake, boolean route, boolean routeCache, boolean autoWatch,
                            boolean indexDrops, boolean gridDrops, boolean sectionSharing, boolean groundXp,
                            int routeLimit, boolean crossChunks, int relayIdle, boolean storageSleep, boolean autoIndex,
                            boolean pileDrops, boolean fitDrops, boolean virtualRoute, int mapEvery, boolean fastLeaves,
                            int leafBudget, int candidateMinimum, boolean singleRecipes, boolean gridRecipes, int terrainMiB,
                            Experiments experiments) {
    public record Experiments(boolean cellCache, boolean water, int wetMerge, int range, int inactive, int repath,
                              boolean memories, boolean furnace, boolean brewing, boolean cooking,
                              boolean automaticHistory, boolean eventSleep, boolean flowCache, int initialMiB,
                              boolean crafter, boolean shulker, boolean mapWake, boolean mapAuto) {}


    public static final Set<String> FEATURES = Set.of(
            "selection", "loads", "biomes", "noise", "palettes", "blend",
            "ranges", "paths", "uniform", "pacing", "goals", "contacts",
            "collisions", "items", "candidates", "slots", "walk");

    public ServerPolicy {
        enabled = Set.copyOf(enabled);
    }

    public int mixedLimit() {
        return switch (priority) {
            case "memory" -> 0;
            case "cpu" -> 8;
            default -> 4;
        };
    }

    /** The configured radius is a hard maximum. Never expand sparse pairs. */
    public int effectiveRange(int neighbours) {
        if (!adaptiveDrops || neighbours >= 12) return dropRange;
        return neighbours < 4 ? 1 : Math.min(3, dropRange);
    }

    public enum Search { SCAN, TYPE, GRID, BOTH }

    /** Automatic selection only uses permitted indexes. Avoid allocating both at once. */
    public Search search(int size, boolean diverse, int occupied) {
        if (!autoIndex) return indexDrops ? (gridDrops ? Search.BOTH : Search.TYPE)
                : gridDrops ? Search.GRID : Search.SCAN;
        int minimum = switch (priority) {
            case "memory" -> 128;
            case "cpu" -> 32;
            default -> 64;
        };
        if (size < minimum) return Search.SCAN;
        if (diverse && indexDrops) return Search.TYPE;
        if (gridDrops && occupied >= 4 && size >= minimum * 2) return Search.GRID;
        return Search.SCAN;
    }

    public String describe() {
        return "Dust | preset=" + preset + " priority=" + priority
                + " hopper=" + interval + "x" + amount + " idle=" + idle
                + " passenger=" + passenger + " confined=" + confined + " crops=" + crops
                + " chestAmount=" + chestAmount + " wake=" + wake
                + " distant=" + distant + " push=" + push
                + " frames=" + frames + " paintings=" + paintings
                + " stands=" + stands + " revisit=" + revisit + " xpGroup=" + xpGroup
                + " drops=" + dropRange + "x filter=" + dropFilter + " dedup=" + sharePackets
                + " adaptiveDrops=" + adaptiveDrops + " xpRest=" + restOrbs + " sample=" + samplePackets
                + " sources=" + watchSources + " full=" + watchFull + " machines=" + watchMachines + " combineXp=" + combineXp
                + " link=" + linkAmount + " intake=" + intake + " route=" + route + " routeCache=" + routeCache
                + " autoWatch=" + autoWatch + " index=" + indexDrops + " grid=" + gridDrops
                + " sections=" + sectionSharing + " groundXp=" + groundXp
                + " routeLimit=" + routeLimit + " crossChunks=" + crossChunks + " relayIdle=" + relayIdle
                + " storageSleep=" + storageSleep + " autoIndex=" + autoIndex
                + " pile=" + pileDrops + " fit=" + fitDrops + " virtual=" + virtualRoute
                + " mapEvery=" + mapEvery + " fastLeaves=" + fastLeaves
                + " leafBudget=" + leafBudget + " candidateMin=" + candidateMinimum
                + " singleRecipes=" + singleRecipes + " gridRecipes=" + gridRecipes + " terrainMiB=" + terrainMiB
                + " tests=" + experiments + " limits=" + packetEntries + "/" + packetKiB + "KiB";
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
        var experiments = new Experiments(flag(settings, "items.cells", false), flag(settings, "items.water", false),
                number(settings, "drops.wetMerge", 1, 8), number(settings, "mob.range", 48, 256),
                number(settings, "mob.inactive", 1, 20), number(settings, "mob.repath", 20, 100),
                flag(settings, "mob.memories", false),
                flag(settings, "sleep.furnace", false), flag(settings, "sleep.brewing", false),
                flag(settings, "recipes.cooking", false), automatic, flag(settings, "sleep.events", false),
                flag(settings, "items.flow", false),
                number(settings, "network.initialMiB", Math.min(2, terrainMiB), terrainMiB),
                flag(settings, "sleep.crafter", false), flag(settings, "sleep.shulker", false),
                flag(settings, "decor.mapWake", true), flag(settings, "decor.mapAuto", false));
        if (experiments.repath() < 20) throw new IllegalArgumentException("mob.repath must be in 20..100");
        var result = new ServerPolicy(preset, priority, features,
                number(settings, "hopper.interval", 8, 64), number(settings, "hopper.amount", batch, 64),
                number(settings, "hopper.idle", 1, 20), number(settings, "mob.passenger", 1, 20),
                number(settings, "mob.confined", 1, 20), flag(settings, "crop.speed", false),
                number(settings, "hopper.chestAmount", batch, 64), flag(settings, "hopper.wake", bulk),
                number(settings, "mob.distant", 1, 20), number(settings, "mob.push", 1, 20),
                number(settings, "decor.frames", 1, 20), number(settings, "decor.paintings", 1, 20),
                number(settings, "decor.stands", 1, 20), flag(settings, "chunk.revisit", aggressive),
                flag(settings, "xp.group", aggressive), flag(settings, "drops.filter", aggressive && !cpu),
                number(settings, "drops.range", aggressive ? 3 : 1, 6),
                flag(settings, "cache.share", aggressive && !cpu),
                number(settings, "cache.entries", memory ? 32 : cpu ? 128 : 64, 512),
                number(settings, "cache.kib", memory ? 2048 : cpu ? 16384 : 8192, 65536),
                flag(settings, "drops.adaptive", false), flag(settings, "xp.rest", false),
                flag(settings, "cache.sample", true), flag(settings, "hopper.sources", false),
                flag(settings, "hopper.full", false), flag(settings, "hopper.machines", false),
                flag(settings, "xp.combine", false),
                number(settings, "hopper.linkAmount", batch, 64), number(settings, "hopper.intake", batch, 64),
                flag(settings, "hopper.route", bulk || virtual), flag(settings, "hopper.routeCache", false),
                flag(settings, "hopper.autoWatch", false), flag(settings, "drops.index", autoIndex),
                flag(settings, "drops.grid", autoIndex), flag(settings, "cache.sections", false),
                flag(settings, "xp.ground", false), number(settings, "hopper.routeLimit", bulk ? 127 : 15, 127),
                flag(settings, "hopper.crossChunks", false), number(settings, "hopper.relayIdle", bulk ? 8 : 1, 64),
                flag(settings, "hopper.storageSleep", bulk), autoIndex,
                flag(settings, "drops.pile", false), flag(settings, "drops.fit", false), virtual,
                number(settings, "decor.mapEvery", 1, 6), flag(settings, "leaves.fast", false),
                number(settings, "leaves.perTick", 8, 1024), number(settings, "candidates.minimum", 64, 4096),
                flag(settings, "recipes.single", false), flag(settings, "recipes.grid", false),
                flag(settings, "network.terrain", false)
                        ? terrainMiB : 0, experiments);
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
