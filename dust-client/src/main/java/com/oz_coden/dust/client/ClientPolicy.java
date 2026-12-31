package com.oz_coden.dust.client;

import com.oz_coden.dust.core.FlatSettings;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

/** Parsed connection defaults. Only publish a fresh gear policy after all keys have passed validation. */
public record ClientPolicy(boolean frames, boolean cacheFrames, boolean hideBorder,
                           boolean cacheBorder, DetailPolicy.Frame frameDetail,
                           boolean signs, DetailPolicy.Outline outline, boolean occlusion,
                           boolean leaves, boolean rest, boolean groups, GearPolicy gear) {
    public static ClientPolicy parse(List<String> lines) {
        var map = new HashMap<String, String>();
        for (String line : FlatSettings.yaml(lines)) {
            String[] pair = line.split("=");
            if (map.put(pair[0], pair[1]) != null) throw new IllegalArgumentException("Repeated key " + pair[0]);
        }
        String preset = map.getOrDefault("preset", "vanilla");
        map.remove("preset");
        if (!Set.of("vanilla", "balanced", "aggressive").contains(preset)) {
            throw new IllegalArgumentException("Invalid client preset " + preset);
        }
        boolean aggressive = preset.equals("aggressive");
        boolean balanced = !preset.equals("vanilla");
        var gear = new GearPolicy();
        for (var subject : GearPolicy.Subject.values()) {
            for (var part : GearPolicy.Part.values()) {
                String key = ("gear." + subject + "." + part).toLowerCase(Locale.ROOT);
                var fallback = aggressive && subject == GearPolicy.Subject.STANDS
                        ? GearPolicy.Display.NEAR : GearPolicy.Display.SHOW;
                gear.set(subject, part, choice(map, key, fallback));
            }
        }
        var policy = new ClientPolicy(flag(map, "frames.reduce", aggressive),
                flag(map, "frames.cache", false), flag(map, "frames.hideBorder", false),
                flag(map, "frames.cacheBorder", false),
                choice(map, "frames.detail", DetailPolicy.Frame.VANILLA),
                flag(map, "signs.reduce", aggressive),
                choice(map, "signs.outline", aggressive ? DetailPolicy.Outline.NEAR : DetailPolicy.Outline.VANILLA),
                flag(map, "occlusion.enabled", balanced), flag(map, "occlusion.leaves", false),
                flag(map, "occlusion.rest", balanced), flag(map, "occlusion.groups", aggressive), gear);
        if (!map.isEmpty()) throw new IllegalArgumentException("Unknown keys " + map.keySet());
        return policy;
    }

    private static boolean flag(Map<String, String> map, String key, boolean fallback) {
        String value = map.remove(key);
        if (value == null) return fallback;
        if (value.equals("true")) return true;
        if (value.equals("false")) return false;
        throw new IllegalArgumentException("Invalid " + key);
    }

    private static <T extends Enum<T>> T choice(Map<String, String> map, String key, T fallback) {
        String value = map.remove(key);
        if (value == null) return fallback;
        for (T item : fallback.getDeclaringClass().getEnumConstants()) {
            if (item.name().toLowerCase(Locale.ROOT).equals(value)) return item;
        }
        throw new IllegalArgumentException("Invalid " + key);
    }
}
