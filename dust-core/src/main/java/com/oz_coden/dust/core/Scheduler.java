package com.oz_coden.dust.core;

/** Single thread, one dispatch in flight. The caller owns execution and recovery. */
public interface Scheduler {
    enum Admission { ACCEPTED, SHARED, DUPLICATE, FULL }

    void advanceTick();
    Admission offer(Work work);
    boolean cancel(String key, String player);
    // Null means no unit fits this pass. Never spin on a null result.
    Work poll(long remainingNanos);
    void complete(long actualNanos);
    int pending();
}
