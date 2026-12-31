package com.oz_coden.dust.client;

/** Preserve nearby content and map mosaics at any distance. */
public final class DetailPolicy {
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
