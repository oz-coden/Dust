package com.oz_coden.dust.benchmark;

import com.oz_coden.dust.core.TickBudget;
import com.oz_coden.dust.core.Work;
import com.oz_coden.dust.optimization.AdaptiveBudget;
import com.oz_coden.dust.optimization.CostModel;
import com.oz_coden.dust.optimization.FairQueue;
import static com.oz_coden.dust.core.Work.Kind.*;
import static com.oz_coden.dust.core.Work.Priority.*;

final class AdaptiveChecks {
    private static void check(boolean pass, String name) {
        if (!pass) throw new AssertionError(name);
    }

    static void run() {
        CostModel model = new CostModel();
        model.record(READ, 100);
        model.record(READ, 180);
        check(model.estimate(READ, 1) == 150, "mean plus error allowance");
        check(model.estimate(GENERATE, 7) == 7, "independent classes");
        model.record(GENERATE, Long.MAX_VALUE);
        for (int i = 0; i < 40; i++) model.advanceTick();
        check(model.estimate(GENERATE, 7) == 7, "stale outlier expiry");

        AdaptiveBudget budget = new AdaptiveBudget(new TickBudget(50, 8), 10);
        check(budget.begin(10, false) == 10, "cold start");
        budget.finish(10);
        check(budget.begin(39, true) == 9, "partial reserve");
        budget.finish(13);
        check(budget.begin(10, false) == 15, "overshoot recovery");
        budget.finish(0);
        check(budget.begin(43, true) == 0, "no loan during overload");
        budget.finish(0);
        check(budget.begin(10, false) == 10, "bounded ramp");

        FairQueue q = new FairQueue(8, 50, 2);
        Work old = new Work("old", "p", PREFETCH, 2, READ);
        q.offer(old);
        q.offer(new Work("one", "p", NEAR, 2, READ));
        check(q.poll(10).key().equals("one"), "priority before aging");
        q.complete(8);
        q.advanceTick();
        check(q.poll(7) == null, "queued jobs use new costs");
        q.offer(new Work("two", "p", NEAR, 2, READ));
        q.advanceTick();
        q.offer(old);
        check(q.poll(8).key().equals("old"), "duplicate preserves age");
        q.complete(8);
        try {
            q.offer(new Work("two", "b", NORMAL, 2, GENERATE));
            throw new AssertionError("conflicting kind");
        } catch (IllegalArgumentException expected) {
            check(q.pending() == 1, "failed offer unchanged");
        }

        for (boolean adaptive : new boolean[]{false, true}) {
            var result = VariableReplay.run(adaptive);
            check(result.equals(VariableReplay.run(adaptive)), "variable replay repeatability");
            check(result.completed() == 1200 && result.workNanos() == 2_720_000_000L, "same work");
            check(result.worstBaseWait() <= 2, "base delay regression");
            check(result.lateTicks() <= (adaptive ? 1 : 53), "tick regression");
            check(result.worstExplorerWait() <= (adaptive ? 23 : 5), "exploration regression");
            check(result.drainTicks() <= (adaptive ? 13 : 5), "drain regression");
        }
    }
}
