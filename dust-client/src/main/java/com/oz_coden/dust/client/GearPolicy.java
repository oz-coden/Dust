package com.oz_coden.dust.client;

import java.util.Arrays;

/** Connection-local display preferences. No references to world objects or item stacks. */
public final class GearPolicy {
    public enum Subject { SELF, OTHERS, MOBS, STANDS }
    public enum Part { ARMOR, GLINT, TRIM, HANDS, WINGS }
    public enum Display { SHOW, NEAR, HIDE }
    private final int[] hidden = new int[Subject.values().length];
    private final int[] distant = new int[Subject.values().length];

    public static int bit(Part part) { return 1 << part.ordinal(); }

    public void set(Subject subject, Part part, Display display) {
        int i = subject.ordinal(), bit = bit(part);
        hidden[i] = (hidden[i] & ~bit) | (display == Display.HIDE ? bit : 0);
        distant[i] = (distant[i] & ~bit) | (display == Display.NEAR ? bit : 0);
    }

    public int mask(Subject subject, double distanceSquared) {
        int i = subject.ordinal();
        return hidden[i] | (distanceSquared > 256 ? distant[i] : 0);
    }

    public void reset() {
        Arrays.fill(hidden, 0);
        Arrays.fill(distant, 0);
    }

    public boolean active() {
        for (int i = 0; i < hidden.length; i++) if ((hidden[i] | distant[i]) != 0) return true;
        return false;
    }
}
