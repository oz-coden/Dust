package com.oz_coden.dust.fabric;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.oz_coden.dust.network.ReuseWindow;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.level.Level;
import java.util.LinkedHashMap;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.level.chunk.LevelChunkSection;

/** Main-thread only. Entries hold section identity tokens and bytes, never levels or chunks. */
public final class RevisitCache {
    public interface Stamp {
        Object dust$stamp();
    }

    private record Key(ResourceKey<Level> dimension, ChunkPos pos) {}

    private static final LinkedHashMap<Key, RevisitCache> CACHE = new LinkedHashMap<>(64, 0.75f, true);
    private Object[] stamps;
    private byte[] data;
    private final ReuseWindow window = new ReuseWindow();

    private RevisitCache() {}

    static void clear() { CACHE.clear(); }
    static int size() { return CACHE.size(); }

    public static void write(FriendlyByteBuf out, LevelChunk chunk, Operation<Void> original) {
        if (!ServerOptions.get().revisit() || out.writerIndex() != 0 || out.capacity() > 131072
                || !(chunk.getLevel() instanceof ServerLevel level) || !level.getServer().isSameThread()) {
            original.call(out, chunk);
            return;
        }
        var entry = CACHE.computeIfAbsent(new Key(level.dimension(), chunk.getPos()), key -> new RevisitCache());
        if (CACHE.size() > 64) CACHE.pollFirstEntry();
        if (!entry.window.tryReuse()) {
            original.call(out, chunk);
            return;
        }
        var sections = chunk.getSections();
        if (entry.matches(sections, out.capacity())) {
            out.writeBytes(entry.data);
            entry.window.hit();
            return;
        }
        entry.data = null;
        entry.stamps = null;
        if (!entry.window.keepAfterMiss()) {
            original.call(out, chunk);
            return;
        }
        var stamps = new Object[sections.length];
        for (int i = 0; i < stamps.length; i++) stamps[i] = ((Stamp) sections[i]).dust$stamp();
        original.call(out, chunk);
        if (out.writerIndex() != out.capacity()) return;
        var bytes = new byte[out.writerIndex()];
        out.getBytes(0, bytes);
        entry.stamps = stamps;
        entry.data = bytes;
    }

    private boolean matches(LevelChunkSection[] sections, int length) {
        if (data == null || data.length != length || stamps.length != sections.length) return false;
        for (int i = 0; i < sections.length; i++) {
            if (((Stamp) sections[i]).dust$stamp() != stamps[i]) return false;
        }
        return true;
    }
}
