package com.oz_coden.dust.server;

import java.util.concurrent.atomic.AtomicReferenceArray;

/** A caller removes a buffer before use, then relinquishes it once after packing.
 * Colliding workers and recursive calls may miss. At most 128 KiB of indices stay idle. */
public final class IndexBuffers {
    public static final int LENGTH = 4096;
    private final AtomicReferenceArray<int[]> slots = new AtomicReferenceArray<>(8);

    private int slot() { return Thread.currentThread().hashCode() & (slots.length() - 1); }

    public int[] poll() {
        return slots.getAndSet(slot(), null);
    }

    public void recycle(int[] indices) {
        if (indices.length == LENGTH) slots.compareAndSet(slot(), null, indices);
    }
}
