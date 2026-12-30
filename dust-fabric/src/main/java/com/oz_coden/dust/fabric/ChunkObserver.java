package com.oz_coden.dust.fabric;

import com.oz_coden.dust.monitor.ChunkActivity;
import com.oz_coden.dust.monitor.ServerMonitor;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerChunkEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents;
import net.minecraft.world.level.chunk.storage.RegionStorageInfo;

/** The dedicated server has one set of counters shared with its region I/O workers. */
public final class ChunkObserver {
    static final ServerMonitor MONITOR = new ServerMonitor();
    private static final ChunkActivity ACTIVITY = MONITOR.activity();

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
}
