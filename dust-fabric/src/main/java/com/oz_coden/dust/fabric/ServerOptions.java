package com.oz_coden.dust.fabric;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.NoSuchFileException;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import net.fabricmc.loader.api.FabricLoader;

/** Immutable server-thread policy. Validate the entire file before changing any switch. */
public record ServerOptions(String preset, String priority, Set<String> enabled, int interval, int amount,
                            int idle, int passenger, int confined, boolean crops, int chestAmount,
                            boolean wake, int distant, int push, int frames, int paintings, int stands,
                            boolean revisit) {
    private static final ServerOptions DEFAULT = new ServerOptions("vanilla", "balanced", Set.of(),
            8, 1, 1, 1, 1, false, 1, false, 1, 1, 1, 1, 1, false);
    private static ServerOptions current = DEFAULT;

    public static ServerOptions get() { return current; }

    public int mixedLimit() {
        return switch (priority) {
            case "memory" -> 0;
            case "cpu" -> 8;
            default -> 4;
        };
    }

    static void reset() {
        RevisitCache.clear();
        current = DEFAULT;
    }

    static String describe() {
        return "Dust | preset=" + current.preset + " priority=" + current.priority
                + " hopper=" + current.interval + "x" + current.amount + " idle=" + current.idle
                + " passenger=" + current.passenger + " confined=" + current.confined + " crops=" + current.crops
                + " chestAmount=" + current.chestAmount + " wake=" + current.wake
                + " distant=" + current.distant + " push=" + current.push
                + " frames=" + current.frames + " paintings=" + current.paintings
                + " stands=" + current.stands + " revisit=" + current.revisit;
    }

    static boolean load() {
        var file = FabricLoader.getInstance().getConfigDir().resolve("dust.properties");
        try {
            apply(Files.readAllLines(file));
        } catch (NoSuchFileException absent) {
            apply(List.of());
        } catch (IOException | IllegalArgumentException error) {
            System.getLogger("Dust").log(System.Logger.Level.ERROR, "Cannot load " + file + ": " + error.getMessage());
            return false;
        }
        return true;
    }

    static void apply(List<String> lines) {
        var next = parse(lines);
        DustServer.configure(next);
        RevisitCache.clear();
        current = next;
    }

    static ServerOptions parse(List<String> lines) {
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
        String preset = choice(settings, "preset", "vanilla", "compatible", "balanced", "performance");
        String priority = choice(settings, "priority", "balanced", "memory", "cpu");
        Set<String> features = new HashSet<>();
        if (!preset.equals("vanilla")) features.addAll(List.of("candidates", "slots", "goals"));
        if (preset.equals("balanced") || preset.equals("performance")) {
            features.addAll(List.of("selection", "ranges", "loads", "uniform", "paths"));
        }
        if (preset.equals("performance")) {
            features.addAll(List.of("noise", "blend", "biomes", "palettes", "walk"));
        }
        for (String name : DustServer.featureNames()) {
            if (flag(settings, "feature." + name, features.contains(name))) features.add(name);
            else features.remove(name);
        }
        var result = new ServerOptions(preset, priority, Set.copyOf(features),
                number(settings, "hopper.interval", 8, 64), number(settings, "hopper.amount", 1, 16),
                number(settings, "hopper.idle", 1, 20), number(settings, "mob.passenger", 1, 20),
                number(settings, "mob.confined", 1, 20), flag(settings, "crop.speed", false),
                number(settings, "hopper.chestAmount", 1, 16), flag(settings, "hopper.wake", false),
                number(settings, "mob.distant", 1, 20), number(settings, "mob.push", 1, 20),
                number(settings, "decor.frames", 1, 20), number(settings, "decor.paintings", 1, 20),
                number(settings, "decor.stands", 1, 20), flag(settings, "chunk.revisit", false));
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
