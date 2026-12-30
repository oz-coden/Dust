package com.oz_coden.dust.network;

/** Per-stream encoding policy. This never authorizes omitting a wire update. */
public final class ReuseWindow {
    private boolean missed;
    private int bypass;

    public boolean tryReuse() {
        if (bypass == 0) return true;
        bypass--;
        return false;
    }

    public void hit() { missed = false; }

    public boolean keepAfterMiss() {
        if (missed) {
            bypass = 8;
            missed = false;
            return false;
        }
        missed = true;
        return true;
    }
}
