package com.oz_coden.dust.network;

import java.util.Arrays;
import java.util.HashMap;
import java.util.LinkedHashMap;

/**
 * One sender and receiver per ordered play connection. The sender owns FIFO eviction.
 * A reference is legal only after the peer has accepted that exact baseline.
 */
public final class ChunkHistory {
    public static final int MAX_BYTES = 16 << 20;
    public static final int MAX_PACKET = 512 << 10;
    private static final int MAX_ENTRIES = 512;
    private static final byte[] EMPTY = new byte[0];

    private ChunkHistory() {}

    public record Key(String dimension, long position) {}

    public record Frame(long revision, long oldest, byte[] body) {
        public Frame {
            if (revision < 1 || oldest < 1 || oldest > revision || body.length > MAX_PACKET) {
                throw new IllegalArgumentException("Invalid chunk frame");
            }
            body = body.clone();
        }

        @Override public byte[] body() { return body.clone(); }
        public boolean reference() { return body.length == 0; }
        public int size() { return body.length; }
    }

    private static final class Entry {
        final Key key;
        final Frame frame;
        boolean confirmed;
        boolean referenced;

        Entry(Key key, Frame frame) { this.key = key; this.frame = frame; }
    }

    public static final class Sender {
        private final int ceiling;
        private int limit;
        // Only coordinates of recently evicted entries. No extra chunk payloads.
        private final LinkedHashMap<Key, Boolean> missed;
        private final LinkedHashMap<Long, Entry> entries = new LinkedHashMap<>();
        private final HashMap<Key, Entry> latest = new HashMap<>();
        private int retained;
        private long revision;

        public Sender(int limit) { this(limit, limit); }

        public Sender(int initial, int limit) {
            if (initial < 1 || initial > limit) throw new IllegalArgumentException("Invalid initial budget");
            if (limit < 1 || limit > MAX_BYTES) throw new IllegalArgumentException("Invalid history budget");
            this.ceiling = limit;
            this.limit = initial;
            this.missed = initial < limit ? new LinkedHashMap<>() : null;
        }

        public int budget() { return limit; }

        public int retained() { return retained; }

        public void acknowledge(long id) {
            var e = entries.get(id);
            if (e != null) e.confirmed = true;
        }

        /** Only a previous reference can request a retry. No coordinates come from the peer. */
        public Key missing(long id) {
            var e = entries.get(id);
            if (e == null || !e.referenced || latest.get(e.key) != e) return null;
            e.referenced = false;
            e.confirmed = false;
            return e.key;
        }

        /** Null selects the native packet path. Pending confirmations never delay an update. */
        public Frame offer(Key key, byte[] bytes) {
            if (bytes.length == 0 || bytes.length > MAX_PACKET || bytes.length > limit) return null;
            var e = latest.get(key);
            if (e != null && Arrays.equals(bytes, e.frame.body)) {
                if (!e.confirmed) return null;
                e.referenced = true;
                return new Frame(e.frame.revision, entries.keySet().iterator().next(), EMPTY);
            }
            if (limit < ceiling && missed.remove(key) != null) {
                limit = Math.min(ceiling, limit * 2);
                if (limit == ceiling) missed.clear();
            }
            while (entries.size() >= MAX_ENTRIES || retained + bytes.length > limit) {
                var old = entries.remove(entries.keySet().iterator().next());
                if (latest.remove(old.key, old) && limit < ceiling && retained + bytes.length > limit) {
                    missed.put(old.key, Boolean.TRUE);
                    if (missed.size() > MAX_ENTRIES) missed.remove(missed.keySet().iterator().next());
                }
                retained -= old.frame.size();
            }
            long id = ++revision;
            var frame = new Frame(id, entries.isEmpty() ? id : entries.keySet().iterator().next(), bytes);
            var next = new Entry(key, frame);
            entries.put(id, next);
            latest.put(key, next);
            retained += bytes.length;
            return frame;
        }
    }

    public static final class Receiver {
        private final LinkedHashMap<Long, Frame> entries = new LinkedHashMap<>();
        private int retained;
        private long last;

        public int retained() { return retained; }

        public byte[] accept(Frame frame) {
            if (frame.reference()) {
                var found = entries.get(frame.revision);
                return found == null ? null : found.body();
            }
            if (frame.revision <= last) throw new IllegalArgumentException("Reordered baseline");
            var oldest = entries.values().iterator();
            while (oldest.hasNext()) {
                var current = oldest.next();
                if (current.revision() >= frame.oldest()) break;
                retained -= current.size();
                oldest.remove();
            }
            if (entries.size() >= MAX_ENTRIES || retained + frame.size() > MAX_BYTES) {
                throw new IllegalArgumentException("Chunk history overflow");
            }
            entries.put(frame.revision, frame);
            retained += frame.size();
            last = frame.revision;
            return frame.body();
        }
    }
}
