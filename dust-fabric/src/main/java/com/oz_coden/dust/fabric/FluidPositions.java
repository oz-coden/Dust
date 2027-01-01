package com.oz_coden.dust.fabric;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;

/** Reuse immutable coordinates only. Every slope search still reads the current world. */
public final class FluidPositions {
    private static FluidPositions active;

    private final long owner = Thread.currentThread().threadId();
    private final BlockPos[] cells = new BlockPos[256];
    private long hits;

    private FluidPositions() {}

    static void configure(boolean enabled) {
        active = enabled ? new FluidPositions() : null;
    }

    static long hits() { return active == null ? 0 : active.hits; }

    public static BlockPos step(BlockPos from, Direction side) {
        var pool = active;
        if (pool == null || pool.owner != Thread.currentThread().threadId() || from.getClass() != BlockPos.class) {
            return from.relative(side);
        }
        int x = from.getX() + side.getStepX();
        int y = from.getY() + side.getStepY();
        int z = from.getZ() + side.getStepZ();
        int slot = (x & 15) | ((z & 15) << 4);
        var pos = pool.cells[slot];
        if (pos != null && pos.getX() == x && pos.getY() == y && pos.getZ() == z) {
            pool.hits++;
            return pos;
        }
        return pool.cells[slot] = new BlockPos(x, y, z);
    }
}
