package com.oz_coden.dust.fabric;

import com.oz_coden.dust.minecraft.SectionStamp;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.level.material.FluidState;
import net.minecraft.world.level.material.Fluids;
import net.minecraft.world.phys.Vec3;

/** Two recent non-falling water currents, scoped to a single item. No world, chunk or position references. */
public final class WaterFlow {
    private static long hits;
    private static Object epoch = new Object();

    private Object generation;
    private Object stamp;
    private long cell;
    private FluidState fluid;
    private Vec3 current;
    // A bounding box often spans two cells. Both entries share one section revision and epoch.
    private long otherCell;
    private FluidState otherFluid;
    private Vec3 otherCurrent;

    static void reset() {
        hits = 0;
        epoch = new Object();
    }

    static long hits() { return hits; }

    public static boolean eligible(ServerLevel level, BlockPos pos, FluidState state) {
        int x = pos.getX(), y = pos.getY(), z = pos.getZ();
        // A non-falling water flow reads the four horizontal neighbours and the layer below.
        return inside(x) && inside(z) && (y & 15) != 0 && !level.isOutsideBuildHeight(y)
                && state.getType() == Fluids.WATER && !state.isFalling() && level.getServer().isSameThread();
    }

    public Vec3 sample(ServerLevel level, BlockPos pos, FluidState state) {
        if (!eligible(level, pos, state)) return state.getFlow(level, pos);
        return sampleEligible(level, pos, state);
    }

    public Vec3 sampleEligible(ServerLevel level, BlockPos pos, FluidState state) {
        int x = pos.getX(), y = pos.getY(), z = pos.getZ();
        var chunk = level.getChunkForCollisions(x >> 4, z >> 4);
        if (!(chunk instanceof LevelChunk loaded) || loaded.getClass() != LevelChunk.class) return state.getFlow(level, pos);
        var section = loaded.getSection(loaded.getSectionIndex(y));
        if (!(section instanceof SectionStamp token)) return state.getFlow(level, pos);
        Object key = token.dust$stamp();
        long location = pos.asLong();
        boolean valid = key == stamp && generation == epoch;
        if (valid) {
            if (fluid == state && cell == location) {
                hits++;
                return current;
            }
            if (otherFluid == state && otherCell == location) {
                hits++;
                return otherCurrent;
            }
        }
        Vec3 result = state.getFlow(level, pos);
        var block = section.getBlockState(x & 15, y & 15, z & 15);
        if (block.is(Blocks.WATER) && block.getFluidState() == state && key == token.dust$stamp()) {
            generation = epoch;
            otherCell = cell;
            otherFluid = valid ? fluid : null;
            otherCurrent = valid ? current : null;
            cell = location;
            fluid = state;
            current = result;
            stamp = key;
        }
        return result;
    }

    private static boolean inside(int coord) { return (coord & 15) > 0 && (coord & 15) < 15; }
}
