package com.oz_coden.dust.fabric;

import com.oz_coden.dust.core.EagerSavePolicy;
import com.oz_coden.dust.server.ServerFeature.Mode;
import java.util.function.BooleanSupplier;

/** Only the ordinary chunk tick carries a pass. All queue ownership stays with Minecraft. */
public final class SavePacing {
    private static SavePacing current = new SavePacing(Mode.OFF);
    private final Mode mode;
    private final EagerSavePolicy policy;
    private long saves;
    private int peak;

    private SavePacing(Mode mode) {
        this.mode = mode;
        policy = new EagerSavePolicy(EagerSavePolicy.Mode.valueOf(mode.name()), System::nanoTime);
    }

    static void begin(long now, long period) { current.policy.begin(now, period); }
    static void end(long now) { current.policy.end(now); }

    public static final class Pass implements BooleanSupplier {
        private final BooleanSupplier budget;
        private final SavePacing session;
        private int count;
        private int queued = -1;
        private int cap;

        // The loop tests the constant repeatedly. Keep one decision for the entire invocation.
        public int limit(Window window, java.util.Set<?> queue, int vanilla) {
            if (queued < 0) queued = queue.size();
            // A busy tick may get no time or have no eligible saves. Do not spend a recovery slot.
            if (count == 0) return vanilla;
            if (cap == 0) cap = session.policy.limit(window.history, queued, vanilla);
            return cap;
        }

        private Pass(BooleanSupplier budget, SavePacing session) {
            this.budget = budget;
            this.session = session;
        }

        @Override public boolean getAsBoolean() { return budget.getAsBoolean(); }

        public void saved() {
            session.saves++;
            session.peak = Math.max(session.peak, ++count);
        }
    }

    /** One per dimension, holding only a bounded count across calls. */
    public static final class Window {
        private final EagerSavePolicy.Window history = new EagerSavePolicy.Window();

        public BooleanSupplier tag(BooleanSupplier budget) {
            return current.mode == Mode.OFF ? budget : new Pass(budget, current);
        }
    }

    static void start(Mode mode) { current = new SavePacing(mode); }
    static void clear() { start(current.mode); }
    static String modeName() { return current.mode.label(); }

    static String counters() {
        var s = current.policy.stats();
        return "candidates=" + s.candidates() + " limited=" + s.limited() + " recovery=" + s.recovery()
                + " ticks=" + s.ticks() + " target=" + s.target()
                + " plan5=" + s.plan5() + " plan10=" + s.plan10()
                + " saves=" + current.saves + " peak=" + current.peak;
    }
}
