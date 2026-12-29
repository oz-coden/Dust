package com.ozcoden.dust.optimization;

import com.ozcoden.dust.core.Scheduler;
import com.ozcoden.dust.core.Work;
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
        boolean refill = true;
        int keys;
    }

    private static final class Entry {
        final Map<String, Work> consumers = new LinkedHashMap<>();

        Work effective() {
            Work first = consumers.values().iterator().next();
            Work.Priority priority = first.priority();
            for (Work w : consumers.values()) {
                if (w.priority().compareTo(priority) < 0) priority = w.priority();
            }
            return priority == first.priority() ? first
                    : new Work(first.key(), first.player(), priority, first.estimateNanos());
        }
    }

    private final Map<String, Entry> entries = new LinkedHashMap<>();
    private final Map<String, Lane> lanes = new LinkedHashMap<>();
    private final ArrayDeque<String> rotation = new ArrayDeque<>();
    private final int capacity;
    private final long quantum;
    private int subscriptions;
    private Work running;

    public FairQueue(int capacity, long quantum) {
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
        if (entry != null && entry.consumers.containsKey(work.player())) {
            entry.consumers.put(work.player(), work);
            return Admission.DUPLICATE;
        }
        if (subscriptions == capacity) return Admission.FULL;
        boolean fresh = entry == null;
        if (fresh) {
            entry = new Entry();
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
        // A second pass starts a new round when every lane exhausted its credit.
        for (long i = 2L * rotation.size(); i > 0; i--) {
            String owner = rotation.getFirst();
            Lane lane = lanes.get(owner);
            Work best = null;
            for (Entry entry : entries.values()) {
                Work w = entry.effective();
                if (w.player().equals(owner) && w.estimateNanos() <= remainingNanos
                        && (best == null || w.priority().compareTo(best.priority()) < 0)) {
                    best = w;
                }
            }
            if (best != null) {
                if (lane.refill) {
                    lane.credit = Math.min(Long.MAX_VALUE - quantum, lane.credit) + quantum;
                    lane.refill = false;
                }
                if (lane.credit >= best.estimateNanos()) {
                    running = best;
                    return best;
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
        String player = running.player();
        Lane lane = lanes.get(player);
        lane.credit -= Math.max(1, actualNanos);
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
