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
                            boolean indexDrops, boolean gridDrops, boolean sectionSharing, boolean groundXp) {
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
                + " limits=" + packetEntries + "/" + packetKiB + "KiB";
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
        String preset = choice(settings, "preset", "vanilla", "compatible", "balanced", "performance", "aggressive");
        boolean aggressive = preset.equals("aggressive");
        String priority = choice(settings, "priority", "balanced", "memory", "cpu");
        Set<String> features = new HashSet<>();
        if (!preset.equals("vanilla")) features.addAll(List.of("candidates", "slots", "goals"));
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
        var result = new ServerPolicy(preset, priority, features,
                number(settings, "hopper.interval", 8, 64), number(settings, "hopper.amount", 1, 64),
                number(settings, "hopper.idle", 1, 20), number(settings, "mob.passenger", 1, 20),
                number(settings, "mob.confined", 1, 20), flag(settings, "crop.speed", false),
                number(settings, "hopper.chestAmount", 1, 64), flag(settings, "hopper.wake", false),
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
                number(settings, "hopper.linkAmount", 1, 64), number(settings, "hopper.intake", 1, 64),
                flag(settings, "hopper.route", false), flag(settings, "hopper.routeCache", false),
                flag(settings, "hopper.autoWatch", false), flag(settings, "drops.index", false),
                flag(settings, "drops.grid", false), flag(settings, "cache.sections", false),
                flag(settings, "xp.ground", false));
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
