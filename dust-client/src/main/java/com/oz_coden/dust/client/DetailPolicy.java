package com.oz_coden.dust.client;

/** Preserve nearby content and map mosaics at any distance. */
public final class DetailPolicy {
    public enum Frame { VANILLA, FLAT, ICON, BORDER, AUTO }

    public static Frame frame(Frame choice, boolean map, boolean scoped, double distanceSquared) {
        if (map || scoped || !Double.isFinite(distanceSquared)) return Frame.VANILLA;
        if (choice == Frame.FLAT) return Frame.FLAT;
        if (distanceSquared <= 64) return Frame.VANILLA;
        if (choice == Frame.AUTO) return distanceSquared <= 256 ? Frame.FLAT : Frame.ICON;
        return choice;
    }

    /** The selected surface faces the viewer after the model's fixed display rotation. */
    public enum Surface { NORTH, SOUTH, UNSUPPORTED }

    public static Surface surface(float x, float y, float z) {
        if (x != 0 || z != 0) return Surface.UNSUPPORTED;
        if (y == 0) return Surface.NORTH;
        return Math.abs(y) == 180 ? Surface.SOUTH : Surface.UNSUPPORTED;
    }

    public static boolean omitBorder(boolean always, Frame detail, boolean map, boolean itemVisible) {
        if (map) return always;
        return itemVisible && (always || detail == Frame.ICON);
    }

    public enum Outline { VANILLA, PLAIN, SHADOW, NEAR, AUTO }

    private DetailPolicy() {}

    public static boolean hide(boolean map, double distanceSquared) {
        return !map && distanceSquared > 16 * 16;
    }

    /** Never introduce a shadow where the original renderer would omit an outline. */
    public static Outline outline(Outline choice, boolean outlined, boolean scoping, double distanceSquared) {
        if (!outlined || scoping) return Outline.VANILLA;
        if (choice == Outline.AUTO) {
            if (distanceSquared <= 36) return Outline.VANILLA;
            return distanceSquared <= 81 ? Outline.SHADOW : Outline.PLAIN;
        }
        if (choice == Outline.NEAR) return distanceSquared <= 36 ? Outline.VANILLA : Outline.SHADOW;
        return choice;
    }

    public static boolean shadow(boolean enabled, boolean glowing, boolean black) {
        return enabled && glowing && !black;
    }
}
