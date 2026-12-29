package com.oz_coden.dust.core;

import java.util.Objects;

/** A ready, optional unit. A key identifies equivalent work across all consumers. */
public record Work(String key, String player, Priority priority, long estimateNanos, Kind kind) {
    public enum Kind { FIXED, READ, GENERATE }

    public Work(String key, String player, Priority priority, long estimateNanos) {
        this(key, player, priority, estimateNanos, Kind.FIXED);
    }

    public enum Priority { NEAR, NORMAL, PREFETCH }

    public Work {
        if (key.isBlank() || player.isBlank() || estimateNanos <= 0) {
            throw new IllegalArgumentException("Missing key, owner or positive cost");
        }
        Objects.requireNonNull(priority);
        Objects.requireNonNull(kind);
    }
}
