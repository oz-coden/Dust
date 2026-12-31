package com.oz_coden.dust.benchmark;

import java.nio.ByteBuffer;
import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.Objects;

/**
 * Offline experiment for an ordered, lossless connection. One instance per world session.
 * Only terrain payloads participate. Routing and transport overhead are out of scope.
 * No game packet is modified or omitted.
 */
public final class TerrainReplay {
    public enum Kind { FULL, SAME, PATCH }
    public record Result(Kind kind, int bytes, boolean retried) {}
    private record Key(String dimension, long position) {}
    private record Entry(long revision, byte[] data) {}

    private static final int HEADER = 1 + Long.BYTES;
    private static final int REFERENCE = HEADER + Long.BYTES;
    private static final int PATCH = REFERENCE + 2 * Integer.BYTES;
    private static final int MAX = 2 * 1024 * 1024;

    private static final class Cache {
        private final LinkedHashMap<Key, Entry> entries = new LinkedHashMap<>(16, .75f, true);
        private final int limit;
        private long used;

        Cache(int limit) { this.limit = limit; }

        void put(Key key, Entry next) {
            var old = entries.remove(key);
            if (old != null) used -= old.data.length;
            if (next.data.length > limit) return;
            while (entries.size() >= 512 || used + next.data.length > limit) {
                used -= entries.pollFirstEntry().getValue().data.length;
            }
            entries.put(key, next);
            used += next.data.length;
        }

        void clear() {
            entries.clear();
            used = 0;
        }
    }

    private final Cache sender;
    private final Cache receiver;
    private long revision;

    public TerrainReplay(int budgetPerSide) {
        if (budgetPerSide < 0) throw new IllegalArgumentException("negative cache size");
        sender = new Cache(budgetPerSide);
        receiver = new Cache(budgetPerSide);
    }

    public void forgetReceiver() { receiver.clear(); }
    public void reset() { sender.clear(); receiver.clear(); }
    public long retained() { return sender.used + receiver.used; }

    private static byte[] full(long id, byte[] data) {
        return ByteBuffer.allocate(HEADER + data.length).put((byte) Kind.FULL.ordinal())
                .putLong(id).put(data).array();
    }

    private static byte[] encode(long id, Entry old, byte[] data) {
        if (old == null || data.length <= Long.BYTES) return full(id, data);
        var base = old.data;
        int prefix = Arrays.mismatch(base, data);
        if (prefix == -1) {
            return ByteBuffer.allocate(REFERENCE).put((byte) Kind.SAME.ordinal())
                    .putLong(id).putLong(old.revision).array();
        }
        int suffix = 0;
        int remaining = Math.min(base.length, data.length) - prefix;
        while (suffix < remaining && base[base.length - 1 - suffix] == data[data.length - 1 - suffix]) {
            suffix++;
        }
        int length = data.length - prefix - suffix;
        if (PATCH + length >= HEADER + data.length) return full(id, data);
        return ByteBuffer.allocate(PATCH + length).put((byte) Kind.PATCH.ordinal())
                .putLong(id).putLong(old.revision).putInt(prefix).putInt(suffix)
                .put(data, prefix, length).array();
    }

    // Input is exclusively the private encoder above, never untrusted network data.
    private static Entry decode(Entry old, byte[] frame) {
        var in = ByteBuffer.wrap(frame);
        var kind = Kind.values()[in.get()];
        long id = in.getLong();
        if (kind == Kind.FULL) return new Entry(id, Arrays.copyOfRange(frame, HEADER, frame.length));
        if (old == null || old.revision != in.getLong()) return null;
        if (kind == Kind.SAME) return new Entry(id, old.data);
        int prefix = in.getInt();
        int suffix = in.getInt();
        byte[] data = new byte[prefix + in.remaining() + suffix];
        System.arraycopy(old.data, 0, data, 0, prefix);
        in.get(data, prefix, in.remaining());
        System.arraycopy(old.data, old.data.length - suffix, data, data.length - suffix, suffix);
        return new Entry(id, data);
    }

    public Result transfer(String dimension, long position, byte[] data) {
        if (data.length > MAX) throw new IllegalArgumentException("oversized terrain payload");
        var key = new Key(Objects.requireNonNull(dimension), position);
        long id = ++revision;
        byte[] frame = encode(id, sender.entries.get(key), data);
        var received = decode(receiver.entries.get(key), frame);
        int sent = frame.length;
        boolean retry = received == null;
        if (retry) {
            frame = full(id, data);
            sent += frame.length;
            received = decode(null, frame);
        }
        if (received == null || received.revision != id || !Arrays.equals(data, received.data)) {
            throw new IllegalStateException("terrain replay mismatch");
        }
        receiver.put(key, received);
        sender.put(key, new Entry(id, data.clone()));
        return new Result(Kind.values()[frame[0]], sent, retry);
    }
}
