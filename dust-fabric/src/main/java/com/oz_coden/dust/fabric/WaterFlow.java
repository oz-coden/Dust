package com.oz_coden.dust.fabric;

import com.oz_coden.dust.minecraft.SectionStamp;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.material.FluidState;
import net.minecraft.world.level.material.Fluids;
import net.minecraft.world.phys.Vec3;

/** Two recent non-falling water currents, scoped to a single item. One immutable position, no world or chunk references. */
public final class WaterFlow {
    private static long hits, positions;
    private static Object epoch = new Object();

    private Object generation;
    private Object stamp, belowStamp;
    private BlockPos position;
    private long cell;
    private FluidState fluid;
    private Vec3 current;
    // A bounding box often spans two cells. Both entries share the same dependency stamps and epoch.
    private long otherCell;
    private FluidState otherFluid;
    private Vec3 otherCurrent;

    private static long requests;
    static long requests() { return requests; }

    static void reset() {
        requests = hits = positions = 0;
        epoch = new Object();
    }

    static long hits() { return hits; }

    static long positions() { return positions; }

    /** Only immutable coordinates are shared. The tracker still updates its height and currents. */
    public BlockPos freeze(BlockPos.MutableBlockPos pos) {
        if (position != null && position.equals(pos)) {
            positions++;
            return position;
        }
        position = pos.immutable();
        return position;
    }

    public static boolean eligible(ServerLevel level, BlockPos pos, FluidState state) {
        int x = pos.getX(), y = pos.getY(), z = pos.getZ();
        // A non-falling water flow reads the four horizontal neighbours and the layer below.
        return ItemSections.interior(x, x) && ItemSections.interior(z, z)
                && !level.isOutsideBuildHeight(y) && !level.isOutsideBuildHeight(y - 1)
                && state.getType() == Fluids.WATER && !state.isFalling() && level.getServer().isSameThread();
    }

    public Vec3 sample(ServerLevel level, BlockPos pos, FluidState state) {
        if (!eligible(level, pos, state)) return state.getFlow(level, pos);
        return sampleEligible(level, pos, state);
    }

    public Vec3 sampleEligible(ServerLevel level, BlockPos pos, FluidState state) {
        int x = pos.getX(), y = pos.getY(), z = pos.getZ();
        requests++;
        var loaded = ItemSections.loaded(level, x, z);
        if (loaded == null) return state.getFlow(level, pos);
        var section = loaded.getSection(loaded.getSectionIndex(y));
        if (!(section instanceof SectionStamp token)) return state.getFlow(level, pos);
        var below = (y & 15) == 0 ? loaded.getSection(loaded.getSectionIndex(y - 1)) : section;
        if (!(below instanceof SectionStamp floor)) return state.getFlow(level, pos);
        Object key = token.dust$stamp();
        Object lower = below == section ? key : floor.dust$stamp();
        long location = pos.asLong();
        boolean valid = key == stamp && lower == belowStamp && generation == epoch;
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
        if (block.is(Blocks.WATER) && block.getFluidState() == state && key == token.dust$stamp()
                && lower == floor.dust$stamp()) {
            generation = epoch;
            otherCell = cell;
            otherFluid = valid ? fluid : null;
            otherCurrent = valid ? current : null;
            cell = location;
            fluid = state;
            current = result;
            stamp = key;
            belowStamp = lower;
        }
        return result;
    }
}
