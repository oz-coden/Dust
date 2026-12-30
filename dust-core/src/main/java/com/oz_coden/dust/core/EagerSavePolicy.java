package com.oz_coden.dust.core;

import java.util.function.LongSupplier;

/** One session per server. A window belongs to a single dimension. Server thread only. */
public final class EagerSavePolicy {
    public enum Mode { OFF, OBSERVE, ON, ADAPTIVE }
    public record Stats(long candidates, long limited, long recovery, long ticks, int target,
                        long plan5, long plan10) {}

    private final Mode mode;
    private final LongSupplier clock;
    private final EagerSaveBudget pressure = new EagerSaveBudget();
    private long ticks, plan5, plan10, limited, recovery;

    public EagerSavePolicy(Mode mode, LongSupplier clock) {
        this.mode = mode;
        this.clock = clock;
    }

    public void begin(long now, long period) {
        if (mode == Mode.ADAPTIVE || mode == Mode.OBSERVE) pressure.begin(now, period);
    }

    public void end(long now) {
        if (pressure.end(now)) ticks++;
    }

    public Stats stats() {
        return new Stats(plan5 + plan10, limited, recovery, ticks,
                mode == Mode.ON ? 5 : pressure.target(), plan5, plan10);
    }

    public static final class Window {
        private EagerSavePolicy session;
        private int consecutive;
    }

    /** Called once per pass after the first successful save, using the initial queue size. */
    public int limit(Window window, int queued, int vanilla) {
        if (window.session != this) {
            window.session = this;
            window.consecutive = 0;
        }
        if (mode == Mode.OFF || vanilla != EagerSaveBudget.FULL || queued <= 5 || queued > vanilla) {
            window.consecutive = 0;
            return vanilla;
        }
        int proposed = mode == Mode.ON ? 5 : pressure.limit(clock.getAsLong());
        if (queued <= proposed) {
            window.consecutive = 0;
            return vanilla;
        }
        if (window.consecutive == 3) {
            window.consecutive = 0;
            recovery++;
            return vanilla;
        }
        window.consecutive++;
        if (proposed == 5) plan5++;
        else plan10++;
        if (mode == Mode.OBSERVE) return vanilla;
        limited++;
        return proposed;
    }
}
