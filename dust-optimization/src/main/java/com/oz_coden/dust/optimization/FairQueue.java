package com.oz_coden.dust.optimization;

import com.oz_coden.dust.core.Scheduler;
import com.oz_coden.dust.core.Work;
import java.util.ArrayDeque;
import java.util.LinkedHashMap;
import java.util.Map;

/**
 * Cost-based deficit rotation for small groups. Each key is charged once, to
 * its oldest remaining subscriber. The highest requested priority wins.
 */
public final class FairQueue implements Scheduler {
    private static final class Lane {
        long credit;
        long lastCharge;
        boolean refill = true;
        int keys;
    }

    private static final class Entry {
        final long created;
        Entry(long created) { this.created = created; }

        final Map<String, Work> consumers = new LinkedHashMap<>();

        Work effective() {
            Work first = consumers.values().iterator().next();
            Work.Priority priority = first.priority();
            for (Work w : consumers.values()) {
                if (w.priority().compareTo(priority) < 0) priority = w.priority();
            }
            return priority == first.priority() ? first
                    : new Work(first.key(), first.player(), priority, first.estimateNanos(), first.kind());
        }
    }

    private final Map<String, Entry> entries = new LinkedHashMap<>();
    private final Map<String, Lane> lanes = new LinkedHashMap<>();
    private final ArrayDeque<String> rotation = new ArrayDeque<>();
    private final int capacity;
    private final long quantum;
    private int subscriptions;
    private Work running;
    private long tick;
    private final long agingTicks;
    private final CostModel costs = new CostModel();

    @Override
    public void advanceTick() {
        idle();
        tick = Math.incrementExact(tick);
        costs.advanceTick();
    }

    public FairQueue(int capacity, long quantum) {
        this(capacity, quantum, 20);
    }

    public FairQueue(int capacity, long quantum, long agingTicks) {
        if (agingTicks < 1) throw new IllegalArgumentException();
        this.agingTicks = agingTicks;
        if (capacity < 1 || quantum < 1) throw new IllegalArgumentException();
        this.capacity = capacity;
        this.quantum = quantum;
    }

    private void idle() {
        if (running != null) throw new IllegalStateException("Complete dispatch first");
    }

    private void attach(String player) {
        Lane lane = lanes.computeIfAbsent(player, p -> {
            rotation.addLast(p);
            return new Lane();
        });
        lane.keys++;
    }

    private void detach(String player) {
        if (--lanes.get(player).keys == 0) {
            lanes.remove(player);
            rotation.remove(player);
        }
    }

    @Override
    public Admission offer(Work work) {
        idle();
        Entry entry = entries.get(work.key());
        if (entry != null && entry.effective().kind() != work.kind()) {
            throw new IllegalArgumentException("Conflicting work kinds for shared key");
        }
        if (entry != null && entry.consumers.containsKey(work.player())) {
            entry.consumers.put(work.player(), work);
            return Admission.DUPLICATE;
        }
        if (subscriptions == capacity) return Admission.FULL;
        boolean fresh = entry == null;
        if (fresh) {
            entry = new Entry(tick);
            entries.put(work.key(), entry);
            attach(work.player());
        }
        entry.consumers.put(work.player(), work);
        subscriptions++;
        return fresh ? Admission.ACCEPTED : Admission.SHARED;
    }

    @Override
    public boolean cancel(String key, String player) {
        idle();
        Entry entry = entries.get(key);
        if (entry == null || !entry.consumers.containsKey(player)) return false;
        String owner = entry.effective().player();
        entry.consumers.remove(player);
        subscriptions--;
        if (entry.consumers.isEmpty()) entries.remove(key);
        if (owner.equals(player)) {
            detach(owner);
            if (!entry.consumers.isEmpty()) attach(entry.effective().player());
        }
        return true;
    }

    private void rotate(Lane lane) {
        lane.refill = true;
        rotation.addLast(rotation.removeFirst());
    }

    @Override
    public Work poll(long remainingNanos) {
        idle();
        if (remainingNanos <= 0) return null;
        // Bound retries even when a large estimate needs several credit refills.
        for (long i = 4L * rotation.size(); i > 0; i--) {
            String owner = rotation.getFirst();
            Lane lane = lanes.get(owner);
            Work best = null;
            long bestCost = 0;
            int bestRank = Integer.MAX_VALUE;
            for (Entry entry : entries.values()) {
                Work w = entry.effective();
                if (!w.player().equals(owner)) continue;
                long cost = costs.estimate(w.kind(), w.estimateNanos());
                if (cost > remainingNanos) continue;
                // LinkedHashMap preserves arrival order within the same rank.
                int rank = tick - entry.created >= agingTicks ? -1 : w.priority().ordinal();
                if (rank < bestRank) {
                    best = w;
                    bestCost = cost;
                    bestRank = rank;
                }
            }
            if (best != null) {
                if (lane.refill) {
                    // Let an idle player recover from a stall when its cost history expires.
                    if (lane.credit < 0 && tick - lane.lastCharge >= CostModel.HISTORY_TICKS) lane.credit = 0;
                    lane.credit = Math.min(Long.MAX_VALUE - quantum, lane.credit) + quantum;
                    lane.refill = false;
                }
                if (lane.credit >= bestCost) {
                    running = bestCost == best.estimateNanos() ? best
                            : new Work(best.key(), owner, best.priority(), bestCost, best.kind());
                    return running;
                }
            }
            rotate(lane);
        }
        return null;
    }

    @Override
    public void complete(long actualNanos) {
        if (running == null) throw new IllegalStateException("No dispatch");
        if (actualNanos < 0) throw new IllegalArgumentException();
        costs.record(running.kind(), actualNanos);
        String player = running.player();
        Lane lane = lanes.get(player);
        lane.credit -= Math.max(1, actualNanos);
        lane.lastCharge = tick;
        subscriptions -= entries.remove(running.key()).consumers.size();
        if (lane.credit <= 0) rotate(lane);
        detach(player);
        running = null;
    }

    @Override
    public int pending() {
        return entries.size();
    }
}
