package com.oz_coden.dust.fabric;

import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.chunk.LevelChunk;

/** Item queries stay in one loaded chunk. Never retain a world or a section in the item cache. */
final class ItemSections {
    private ItemSections() {}

    static LevelChunk loaded(ServerLevel level, int x, int z) {
        var chunk = level.getChunkForCollisions(x >> 4, z >> 4);
        return chunk != null && chunk.getClass() == LevelChunk.class ? (LevelChunk) chunk : null;
    }

    static boolean bounded(int min, int max) {
        return min > -30_000_000 && max < 30_000_000 && min <= max && max - min <= 1;
    }

    static boolean interior(int min, int max) {
        return bounded(min, max) && ((min - 1) >> 4) == ((max + 1) >> 4);
    }
}
