package com.oz_coden.dust.core;

import java.util.ArrayList;
import java.util.List;
import java.util.regex.Pattern;

/** A small YAML subset for flat, dotted keys and plain scalar values only. */
public final class FlatSettings {
    private static final Pattern ENTRY = Pattern.compile(
            "([a-zA-Z][a-zA-Z0-9_.-]*): +([a-zA-Z0-9_-]+)(?: +#.*)?");

    private FlatSettings() {}

    public static List<String> yaml(List<String> lines) {
        var result = new ArrayList<String>();
        for (int i = 0; i < lines.size(); i++) {
            String line = lines.get(i).stripTrailing();
            if (i == 0 && line.startsWith("\uFEFF")) line = line.substring(1);
            if (line.isBlank() || line.stripLeading().startsWith("#")) continue;
            var match = ENTRY.matcher(line);
            if (!match.matches()) throw new IllegalArgumentException("Expected flat key: value at line " + (i + 1));
            result.add(match.group(1) + "=" + match.group(2));
        }
        return List.copyOf(result);
    }
}
