package com.oz_coden.dust.benchmark;

import com.oz_coden.dust.core.TickBudget;
import com.oz_coden.dust.core.Work;
import com.oz_coden.dust.optimization.FairQueue;
import static com.oz_coden.dust.core.Scheduler.Admission.*;
import static com.oz_coden.dust.core.Work.Priority.*;

public final class Checks {
    private static void check(boolean condition, String label) {
        if (!condition) throw new AssertionError(label);
    }

    private static void budget() {
        TickBudget b = new TickBudget(50, 5);
        check(b.available(30, 20, 0) == 15, "prediction");
        check(b.available(20, 44, 5) == 1, "wall clock");
        check(b.available(30, 44, 14) == 1, "no double charge");
        check(b.available(46, 0, 0) == 0, "overload");
        check(b.available(0, 51, 2) == 0, "late tick");
    }

    private static void sharing() {
        FairQueue q = new FairQueue(2, 4);
        Work a = new Work("shared", "a", PREFETCH, 3);
        Work b = new Work("shared", "b", NEAR, 3);
        check(q.offer(a) == ACCEPTED && q.offer(b) == SHARED, "coalescing");
        check(q.offer(a) == DUPLICATE, "duplicate at capacity");
        check(q.offer(new Work("extra", "a", NORMAL, 1)) == FULL, "bounded");
        check(q.cancel("shared", "a") && q.pending() == 1, "retain consumer");
        check(!q.cancel("shared", "a"), "idempotent");
        check(q.poll(2) == null && b.equals(q.poll(3)), "transfer and fit");
        try {
            q.cancel("shared", "b");
            throw new AssertionError("cancel running");
        } catch (IllegalStateException expected) {
            q.complete(3);
        }
        check(q.offer(b) == ACCEPTED && q.cancel("shared", "b"), "reuse");
        check(q.pending() == 0 && q.poll(100) == null, "last consumer");
    }

    private static void rotation() {
        FairQueue q = new FairQueue(32, 4);
        for (int i = 0; i < 8; i++) {
            q.offer(new Work("a" + i, "a", NORMAL, 1));
            q.offer(new Work("b" + i, "b", NORMAL, 2));
        }
        q.offer(new Work("urgent", "a", NEAR, 1));
        check(q.poll(10).key().equals("urgent"), "priority");
        q.complete(4);
        check(q.poll(10).key().equals("b0"), "actual cost");
        q.complete(2);
        check(q.poll(10).key().equals("b1"), "credit");
        q.complete(2);
        check(q.poll(10).key().equals("a0"), "rotation and FIFO");
        q.complete(1);
        FairQueue solo = new FairQueue(3, 4);
        for (int i = 0; i < 3; i++) solo.offer(new Work("k" + i, "a", NORMAL, 3));
        for (int i = 0; i < 3; i++) {
            check(solo.poll(3) != null, "solo refill");
            solo.complete(3);
        }
    }

    private static void staleDebt() {
        FairQueue q = new FairQueue(3, 4);
        q.offer(new Work("stall", "a", NORMAL, 1, Work.Kind.READ));
        q.offer(new Work("next", "a", NORMAL, 1, Work.Kind.READ));
        q.offer(new Work("other", "b", NORMAL, 1));
        check(q.poll(4).key().equals("stall"), "stall dispatched");
        q.complete(1_000_000);
        check(q.poll(4).key().equals("other"), "other player progresses");
        q.complete(1);
        for (int i = 0; i < 40; i++) {
            check(q.poll(4) == null, "fresh cost still blocks oversized read");
            q.advanceTick();
        }
        Work next = q.poll(4);
        check(next != null && next.key().equals("next"), "stale debt blocked recovered player");
        q.complete(1);
    }

    public static void main(String[] args) {
        budget();
        AdaptiveChecks.run();
        EagerSaveChecks.run();
        ServerChecks.run();
        WindowChecks.run();
        ChunkActivityChecks.run();
        TimingChecks.run();
        TraceChecks.run();
        EmptyChunkDispatchChecks.run();
        RangeResultsChecks.run();
        BiomeCellChecks.run();
        sharing();
        rotation();
        staleDebt();
        Replay.Result r = Replay.run();
        check(r.equals(Replay.run()), "determinism");
        check(r.completed() == 1600 && r.workNanos() == 3_200_000_000L, "accounting");
        check(r.worstBaseWaitTicks() <= 2, "base delay");
        check(r.backlog() <= 322 && r.drainTicks() <= 64, "drain regression");
        System.out.println("Scheduler checks passed");
    }
}
