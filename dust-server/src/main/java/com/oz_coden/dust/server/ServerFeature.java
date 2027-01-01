package com.oz_coden.dust.server;

import java.util.List;
import java.util.Locale;

/** Command-controlled server features. Names and preset membership are independent of the loader. */
public enum ServerFeature {
    SELECTION, LOADS, BIOMES, NOISE, PALETTES, BLEND, RANGES, PATHS, UNIFORM, PACING,
    GOALS, CONTACTS, COLLISIONS, ITEMS, CANDIDATES, SLOTS, WALK, PACKING, NAVIGATION, ORES;

    public enum Mode {
        OFF, VERIFY, ON, OBSERVE, ADAPTIVE;

        public String label() { return name().toLowerCase(Locale.ROOT); }
    }

    private final String id = name().toLowerCase(Locale.ROOT);

    public String id() { return id; }
    public String key() { return "feature." + id; }

    public List<Mode> modes() {
        return switch (this) {
            case LOADS -> List.of(Mode.OFF, Mode.OBSERVE, Mode.ON);
            case PACING -> List.of(Mode.OFF, Mode.OBSERVE, Mode.ON, Mode.ADAPTIVE);
            case RANGES -> List.of(Mode.OFF, Mode.ON);
            default -> List.of(Mode.OFF, Mode.VERIFY, Mode.ON);
        };
    }

    boolean enabledByDefault(String preset) {
        if (preset.equals("full")) return true;
        if (preset.equals("optimized")) {
            return switch (this) {
                case SELECTION, LOADS, PACING -> false;
                case BIOMES, NOISE, PALETTES, BLEND, RANGES, PATHS, UNIFORM, GOALS, CONTACTS,
                        COLLISIONS, ITEMS, CANDIDATES, SLOTS, WALK, PACKING, NAVIGATION, ORES -> true;
            };
        }
        return switch (this) {
            case GOALS, SLOTS -> !preset.equals("vanilla") && !preset.equals("bulk");
            case SELECTION, RANGES, LOADS, UNIFORM, PATHS ->
                    preset.equals("balanced") || preset.equals("performance") || preset.equals("aggressive");
            case NOISE, BLEND, BIOMES, PALETTES, WALK -> preset.equals("performance") || preset.equals("aggressive");
            case CANDIDATES -> preset.equals("aggressive");
            case ORES, NAVIGATION, PACKING, PACING, CONTACTS, COLLISIONS, ITEMS -> false;
        };
    }
}
