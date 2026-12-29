package com.oz_coden.dust.benchmark;

import com.oz_coden.dust.core.Scheduler;
import com.oz_coden.dust.core.TickBudget;
import com.oz_coden.dust.core.Work;
import com.oz_coden.dust.optimization.AdaptiveBudget;
import com.oz_coden.dust.optimization.FairQueue;
import java.util.HashMap;
import java.util.Map;

/** Identical arrivals and actual costs across the fixed and adaptive runs. */
public final class VariableReplay {
    private static final long MS = 1_000_000L;
    private static final int TICKS = 200;
    private record Job(int arrival, long cost, boolean base) {}
    public record Result(int completed, int lateTicks, int worstBaseWait, int worstExplorerWait,
                         int backlog, int drainTicks, long workNanos) {}

    public static Result run(boolean adaptive) {
        TickBudget tickBudget = new TickBudget(50 * MS, 5 * MS);
        AdaptiveBudget control = new AdaptiveBudget(tickBudget, 3 * MS);
        Scheduler queue = new FairQueue(1024, 5 * MS);
        Map<String, Job> jobs = new HashMap<>();
        int tick = 0, completed = 0, late = 0, baseWait = 0, explorerWait = 0, backlog = 0;
        long total = 0;
        while (tick < TICKS || !jobs.isEmpty()) {
            if (tick >= TICKS + 500) throw new IllegalStateException("Outstanding " + jobs.size());
            queue.advanceTick();
            boolean backlogged = queue.pending() > 0;
            if (tick < TICKS) {
                for (int i = 0; i < 6; i++) {
                    boolean base = i >= 2;
                    String key = tick + "/" + i;
                    long cost = base ? MS : (tick % 50 >= 35 ? 9 : 2 + (tick + i) % 3) * MS;
                    Work.Kind kind = base ? Work.Kind.READ : Work.Kind.GENERATE;
                    Work work = new Work(key, base ? "base" + i : "explorer",
                            base ? Work.Priority.NEAR : Work.Priority.NORMAL,
                            base ? MS : 3 * MS, adaptive ? kind : Work.Kind.FIXED);
                    if (queue.offer(work) != Scheduler.Admission.ACCEPTED) {
                        throw new IllegalStateException("Dropped " + key);
                    }
                    jobs.put(key, new Job(tick, cost, base));
                }
            }
            long mandatory = (tick < TICKS && tick % 50 >= 45 ? 41 : 29) * MS;
            long limit = adaptive ? control.begin(mandatory, backlogged)
                    : tickBudget.available(mandatory, mandatory, 0);
            long spent = 0;
            Work w;
            while ((w = queue.poll(limit - spent)) != null) {
                Job job = jobs.remove(w.key());
                int age = tick - job.arrival();
                if (job.base()) baseWait = Math.max(baseWait, age);
                else explorerWait = Math.max(explorerWait, age);
                spent += job.cost();
                queue.complete(job.cost());
                completed++;
            }
            if (adaptive) control.finish(spent);
            if (mandatory + spent > tickBudget.period()) late++;
            total += spent;
            if (++tick == TICKS) backlog = queue.pending();
        }
        return new Result(completed, late, baseWait, explorerWait, backlog, tick - TICKS, total);
    }
}
