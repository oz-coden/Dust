package com.oz_coden.dust.benchmark;

import com.oz_coden.dust.core.Scheduler;
import com.oz_coden.dust.core.TickBudget;
import com.oz_coden.dust.core.Work;
import com.oz_coden.dust.optimization.FairQueue;
import java.util.HashMap;
import java.util.Map;

/** Synthetic time only. Four base players share a tick with a bursty explorer. */
public final class Replay {
    private static final long MS = 1_000_000L;
    private static final int TICKS = 200;
    private static final TickBudget BUDGET = new TickBudget(50 * MS, 5 * MS);

    public record Result(int completed, int worstBaseWaitTicks, int backlog,
                         int drainTicks, long workNanos) {}

    public static Result run() {
        Scheduler queue = new FairQueue(512, 4 * MS);
        Map<String, Integer> arrivals = new HashMap<>();
        int completed = 0;
        int wait = 0;
        int backlog = 0;
        int tick = 0;
        long total = 0;
        while (tick < TICKS || queue.pending() > 0) {
            queue.advanceTick();
            if (tick >= TICKS + 500) throw new IllegalStateException("Drain timed out");
            if (tick < TICKS) {
                for (int i = 0; i < 8; i++) {
                    String key = tick + "/" + i;
                    Work w = i < 4
                            ? new Work(key, "explorer", Work.Priority.NORMAL, 3 * MS)
                            : new Work(key, "base" + i, Work.Priority.NEAR, MS);
                    if (queue.offer(w) != Scheduler.Admission.ACCEPTED) {
                        throw new IllegalStateException("Rejected " + w);
                    }
                    arrivals.put(key, tick);
                }
            }
            long mandatory = (tick < TICKS && tick % 50 >= 40 ? 41 : 30) * MS;
            long spent = 0;
            Work next;
            while ((next = queue.poll(BUDGET.available(mandatory, mandatory + spent, spent))) != null) {
                int age = tick - arrivals.remove(next.key());
                if (next.priority() == Work.Priority.NEAR) wait = Math.max(wait, age);
                long cost = next.estimateNanos();
                spent += cost;
                total += cost;
                queue.complete(cost);
                completed++;
            }
            tick++;
            if (tick == TICKS) backlog = queue.pending();
        }
        if (!arrivals.isEmpty()) throw new IllegalStateException("Lost requests");
        return new Result(completed, wait, backlog, tick - TICKS, total);
    }

    public static void main(String[] args) {
        System.out.println(run());
        System.out.println("Fixed    " + VariableReplay.run(false));
        System.out.println("Adaptive " + VariableReplay.run(true));
    }
}
