package com.oz_coden.dust.fabric;

import com.oz_coden.dust.monitor.ChunkActivity;
import java.util.Locale;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerChunkEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents;
import net.minecraft.world.level.chunk.storage.RegionStorageInfo;

/** The dedicated server has one set of counters shared with its region I/O workers. */
public final class ChunkObserver {
    private static final ChunkActivity ACTIVITY = new ChunkActivity();

    private ChunkObserver() {}

    static void register() {
        ServerChunkEvents.CHUNK_LOAD.register((level, chunk, generated) -> ACTIVITY.loaded(generated));
        ServerChunkEvents.CHUNK_UNLOAD.register((level, chunk) -> ACTIVITY.unloaded());
        ServerLifecycleEvents.BEFORE_SAVE.register((server, flush, force) ->
                ACTIVITY.beginSave(System.nanoTime()));
        ServerLifecycleEvents.AFTER_SAVE.register((server, flush, force) ->
                ACTIVITY.endSave(System.nanoTime(), flush));
    }

    public static void regionRead(RegionStorageInfo info, boolean found) {
        if ("chunk".equals(info.type())) ACTIVITY.read(found);
    }

    public static void regionWritten(RegionStorageInfo info, int recordBytes) {
        if ("chunk".equals(info.type())) ACTIVITY.written(recordBytes);
    }

    static void clear() {
        ACTIVITY.clear();
    }

    static String report() {
        ChunkActivity.Stats s = ACTIVITY.snapshot();
        String totals = "Dust | since reset | generated=" + s.generated() + " existing=" + s.existing()
                + " unloaded=" + s.unloaded() + " | region reads=" + s.reads() + " empty=" + s.emptyReads()
                + " writes=" + s.writes() + " recordBytes=" + s.recordBytes()
                + " | server saves=" + s.saves() + " flushes=" + s.flushes();
        if (s.saves() == 0) return totals;
        return totals + String.format(Locale.ROOT, " last=%.2f ms max=%.2f ms",
                s.lastSaveNanos() / 1e6, s.maxSaveNanos() / 1e6);
    }
}
