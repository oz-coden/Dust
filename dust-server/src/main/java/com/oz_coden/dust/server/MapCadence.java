package com.oz_coden.dust.server;

/** Called once per vanilla map update. The first visible sample and a new map are always due. */
public final class MapCadence {
    // Revision tokens are opaque and do not retain the map or its world.
    public interface Colors { Object dust$colors(); }

    private Object colors;
    private int previous;
    private int period;
    private int remaining;

    public boolean due(int map, int every, int frameId, Object revision) {
        boolean changed = colors != revision;
        colors = revision;
        // Advance the normal schedule even when a color change forces an extra update.
        return due(map, every, frameId) || changed;
    }

    public boolean due(int map, int every, int frameId) {
        if (period != every || previous != map) {
            previous = map;
            period = every;
            remaining = Math.floorMod(frameId, every);
        } else if (remaining > 0) {
            remaining--;
            return false;
        } else {
            remaining = every - 1;
        }
        return true;
    }
}
