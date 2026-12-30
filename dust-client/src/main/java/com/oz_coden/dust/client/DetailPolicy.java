package com.oz_coden.dust.client;

/** Preserve nearby content and map mosaics at any distance. */
public final class DetailPolicy {
    private DetailPolicy() {}

    public static boolean hide(boolean map, double distanceSquared) {
        return !map && distanceSquared > 16 * 16;
    }
}
