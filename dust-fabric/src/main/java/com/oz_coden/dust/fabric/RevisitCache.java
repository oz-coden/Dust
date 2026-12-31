package com.oz_coden.dust.fabric;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.oz_coden.dust.network.ReuseWindow;
import java.nio.ByteBuffer;
import java.util.Arrays;
import java.util.HashMap;
import java.util.LinkedHashMap;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.level.chunk.LevelChunkSection;

/** Server-thread only. Never retain a Netty buffer, chunk or level beyond write(). */
public final class RevisitCache {
    public interface Stamp {
        Object dust$stamp();
    }

    private record Key(ResourceKey<Level> dimension, ChunkPos pos) {}

    private static final class Payload {
        final byte[] bytes;
        final ByteBuffer key;
        final Long sample;
        int refs = 1;

        Payload(FriendlyByteBuf out, boolean shared, Long sample) {
            this.sample = sample;
            bytes = new byte[out.writerIndex()];
            out.getBytes(0, bytes);
            key = shared ? ByteBuffer.wrap(bytes).asReadOnlyBuffer() : null;
        }
    }

    private static final LinkedHashMap<Key, RevisitCache> CACHE = new LinkedHashMap<>(64, 0.75f, true);
    private static final HashMap<ByteBuffer, Payload> SHARED = new HashMap<>();
    private static final HashMap<Long, Payload> SAMPLES = new HashMap<>();
    private static int retained;
    private static long shares, hits, evictions;
    private Object[] stamps;
    private Payload[] parts;
    private int length;
    private final ReuseWindow window = new ReuseWindow();

    private RevisitCache() {}

    static void clear() {
        CACHE.clear();
        SHARED.clear();
        SAMPLES.clear();
        retained = 0;
        hits = shares = evictions = 0;
    }

    static void unload(ServerLevel level) {
        CACHE.entrySet().removeIf(entry -> {
            if (!entry.getKey().dimension().equals(level.dimension())) return false;
            entry.getValue().release();
            return true;
        });
    }

    static int size() { return CACHE.size(); }
    static int bytes() { return retained; }
    static long shared() { return shares; }
    static int pooled() { return SHARED.size() + SAMPLES.size(); }

    static String report() {
        return " | packets=" + size() + " bytes=" + retained + " hits=" + hits
                + " shared=" + shares + " evictions=" + evictions;
    }

    private void release() {
        if (parts == null) return;
        for (var data : parts) {
            if (--data.refs != 0) continue;
            retained -= data.bytes.length;
            if (data.key != null) SHARED.remove(data.key);
            if (data.sample != null) SAMPLES.remove(data.sample, data);
        }
        parts = null;
        stamps = null;
    }

    private static void evict() {
        CACHE.pollFirstEntry().getValue().release();
        evictions++;
    }

    // Sample only to narrow candidates. A collision never authorizes reuse.
    private static long sample(FriendlyByteBuf out, int length) {
        long code = length;
        if (length >= 8) {
            for (int i = 0; i <= 8; i++) {
                code = Long.rotateLeft(code, 7) * 31 + out.getLong((length - 8) * i / 8);
            }
        }
        return code;
    }

    private static boolean equal(FriendlyByteBuf out, int length, byte[] bytes) {
        if (length != bytes.length) return false;
        if (!out.hasArray()) return out.nioBuffer(0, length).equals(ByteBuffer.wrap(bytes));
        int start = out.arrayOffset();
        return Arrays.equals(out.array(), start, start + length, bytes, 0, length);
    }

    public static void write(FriendlyByteBuf out, LevelChunk chunk, Operation<Void> original) {
        var options = ServerOptions.get();
        if (!options.revisit() || out.writerIndex() != 0 || out.capacity() > 131072
                || out.capacity() > options.packetKiB() * 1024
                || !(chunk.getLevel() instanceof ServerLevel level) || !level.getServer().isSameThread()) {
            original.call(out, chunk);
            return;
        }
        var key = new Key(level.dimension(), chunk.getPos());
        var entry = CACHE.computeIfAbsent(key, unused -> new RevisitCache());
        if (CACHE.size() > options.packetEntries()) evict();
        if (!entry.window.tryReuse()) {
            original.call(out, chunk);
            return;
        }
        var sections = chunk.getSections();
        if (entry.matches(sections, out.capacity())) {
            for (var part : entry.parts) out.writeBytes(part.bytes);
            entry.window.hit();
            hits++;
            return;
        }
        entry.release();
        if (!entry.window.keepAfterMiss()) {
            original.call(out, chunk);
            return;
        }
        var stamps = new Object[sections.length];
        for (int i = 0; i < stamps.length; i++) stamps[i] = ((Stamp) sections[i]).dust$stamp();
        original.call(out, chunk);
        int length = out.writerIndex();
        // A nested write or reload may have evicted or replaced this entry.
        if (length != out.capacity() || length > 131072 || length > options.packetKiB() * 1024
                || CACHE.get(key) != entry || entry.parts != null) return;
        boolean share = options.sharePackets() && out.nioBufferCount() == 1;
        Payload[] parts = null;
        if (share && options.sectionSharing() && sections.length > 0) {
            int total = 0;
            int[] sizes = new int[sections.length];
            for (int i = 0; i < sections.length; i++) {
                sizes[i] = sections[i].getSerializedSize();
                total += sizes[i];
            }
            if (total == length) {
                parts = new Payload[sizes.length];
                int start = 0;
                for (int i = 0; i < sizes.length; i++) {
                    // Non-retaining views only for comparison. Copy private bytes on each miss.
                    var view = new FriendlyByteBuf(out.slice(start, sizes[i]));
                    parts[i] = acquire(view, true, options.samplePackets());
                    start += sizes[i];
                }
            }
        }
        if (parts == null) parts = new Payload[]{acquire(out, share, options.samplePackets())};
        entry.stamps = stamps;
        entry.parts = parts;
        entry.length = length;
        while (retained > options.packetKiB() * 1024) evict();
    }

    private static Payload acquire(FriendlyByteBuf out, boolean share, boolean sampling) {
        int length = out.writerIndex();
        Long sample = share && sampling ? sample(out, length) : null;
        boolean fullKey = share && sample == null;
        Payload payload = null;
        if (sample != null) {
            payload = SAMPLES.get(sample);
            if (payload != null && !equal(out, length, payload.bytes)) {
                // Store this distinct payload privately and leave the existing index intact.
                sample = null;
                payload = null;
            }
        } else if (fullKey) {
            payload = SHARED.get(out.nioBuffer(0, length));
        }
        if (payload == null) {
            payload = new Payload(out, fullKey, sample);
            retained += length;
            if (fullKey) SHARED.put(payload.key, payload);
            if (sample != null) SAMPLES.put(sample, payload);
        } else {
            payload.refs++;
            shares++;
        }
        return payload;
    }

    private boolean matches(LevelChunkSection[] sections, int length) {
        if (parts == null || this.length != length || stamps.length != sections.length) return false;
        for (int i = 0; i < sections.length; i++) {
            if (((Stamp) sections[i]).dust$stamp() != stamps[i]) return false;
        }
        return true;
    }
}
