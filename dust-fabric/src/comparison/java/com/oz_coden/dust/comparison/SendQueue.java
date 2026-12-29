package com.oz_coden.dust.comparison;

import it.unimi.dsi.fastutil.longs.LongOpenHashSet;
import it.unimi.dsi.fastutil.longs.LongSet;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ChunkMap;
import net.minecraft.server.network.PlayerChunkSender;
import net.minecraft.world.level.ChunkPos;

/** An isolated sender with one available nearest chunk and a backlog. No network traffic. */
final class SendQueue {
    static final int BATCHES = 256;

    private SendQueue() {}

    static long measure(GameTestHelper test) throws ReflectiveOperationException {
        var map = test.getLevel().getChunkSource().chunkMap;
        var center = ChunkPos.containing(test.absolutePos(BlockPos.ZERO));
        var ready = map.getChunkToSend(center.pack());
        if (ready == null) throw new AssertionError("Arena not ready");
        var sender = new PlayerChunkSender(false);
        var pending = PlayerChunkSender.class.getDeclaredField("pendingChunks");
        var quota = PlayerChunkSender.class.getDeclaredField("batchQuota");
        var select = PlayerChunkSender.class.getDeclaredMethod("collectChunksToSend", ChunkMap.class, ChunkPos.class);
        pending.setAccessible(true);
        quota.setAccessible(true);
        select.setAccessible(true);
        var keys = (LongSet) pending.get(sender);
        for (int i = 1; i < 512; i++) keys.add(new ChunkPos(center.x() + 32 + i, center.z()).pack());
        var remaining = new LongOpenHashSet(keys);
        quota.setFloat(sender, 1.0f);
        long elapsed = 0;
        for (int i = -64; i < BATCHES; i++) {
            keys.add(center.pack());
            long start = System.nanoTime();
            var batch = (List<?>) select.invoke(sender, map, center);
            long duration = System.nanoTime() - start;
            if (i >= 0) elapsed += duration;
            if (batch.size() != 1 || batch.getFirst() != ready || !keys.equals(remaining)
                    || quota.getFloat(sender) != 1.0f) throw new AssertionError("Send queue changed");
        }
        return elapsed;
    }
}
