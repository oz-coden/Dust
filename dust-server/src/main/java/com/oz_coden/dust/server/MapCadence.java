package com.oz_coden.dust.server;

/** Called once per vanilla map update. The first visible sample and a new map are always due. */
public final class MapCadence {
    public interface Colors { Revision dust$colors(); }

    /** One lazy token per observed map. Each frame keeps its own last-seen number. */
    public static final class Revision {
        private long number;

        public void changed() { number++; }
    }

    private Revision colors;
    private long last;
    private int previous;
    private int period;
    private int remaining;
    private int streak;
    private int normal;

    /** For busy maps return to vanilla checks for a bounded window, without reading revisions. */
    public boolean normal(int map, int every, int frameId) {
        if (period != every || previous != map) {
            normal = streak = 0;
            colors = null;
        }
        if (normal == 0) return false;
        normal--;
        due(map, every, frameId);
        return true;
    }

    public boolean adaptive(int map, int every, int frameId, Revision revision) {
        boolean changed = colors != revision || last != revision.number;
        if (changed && colors != null && previous == map && period == every) {
            if (++streak == 3) {
                normal = 8;
                streak = 0;
            }
        } else {
            streak = 0;
        }
        return due(map, every, frameId, revision);
    }

    public boolean due(int map, int every, int frameId, Revision revision) {
        boolean changed = colors != revision || last != revision.number;
        colors = revision;
        last = revision.number;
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
