package com.oz_coden.dust.fabric;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import com.oz_coden.dust.server.ServerPolicy;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.Container;
import net.minecraft.world.RandomizableContainer;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.ChestBlock;
import net.minecraft.world.level.block.HopperBlock;
import net.minecraft.world.level.block.entity.BarrelBlockEntity;
import net.minecraft.world.level.block.entity.ChestBlockEntity;
import net.minecraft.world.level.block.entity.HopperBlockEntity;
import net.minecraft.world.level.block.state.properties.ChestType;
import net.minecraft.world.level.block.state.BlockState;

/** Direct insertion with optional same-chunk relay validation. Never hold items in transit. */
public final class HopperRoute {
    public interface Relay {
        void dust$traversed(ServerPolicy options);
    }

    private static long reused;
    static long reused() { return reused; }
    static void reset() { reused = 0; }

    // A successful walk can bind one source to one output. The source owns the binding.
    // Recheck live inventories and states on every use, even within the same game tick.
    private record Line(ServerPolicy policy, Direction input, HopperBlockEntity[] relays,
                        BlockState[] states, int length, BlockPos end, BlockState terminal, Direction output) {
        boolean valid(Level level, HopperBlockEntity first, Direction face, ServerPolicy options) {
            if (policy != options || face != input || first != relays[0]) return false;
            for (int i = 0; i < length; i++) {
                var relay = relays[i];
                if (relay.isRemoved() || relay.getLevel() != level || relay.getBlockState() != states[i]
                        || relay.getLootTable() != null || !relay.isEmpty()) return false;
            }
            return true;
        }
    }

    private Line line;
    private final BlockPos[] steps = new BlockPos[16];

    public static boolean storage(Container container) {
        return (container.getClass() == BarrelBlockEntity.class || container.getClass() == ChestBlockEntity.class)
                && ((RandomizableContainer) container).getLootTable() == null;
    }

    private BlockPos next(int i, BlockPos pos, Direction facing) {
        BlockPos saved = steps[i];
        if (saved == null || saved.getX() != pos.getX() + facing.getStepX()
                || saved.getY() != pos.getY() + facing.getStepY() || saved.getZ() != pos.getZ() + facing.getStepZ()) {
            steps[i] = saved = pos.relative(facing);
        }
        return saved;
    }

    public static boolean send(Level level, HopperBlockEntity source, HopperBlockEntity first,
                               Direction face, HopperRoute cache) {
        BlockPos start = source.getBlockPos();
        BlockPos pos = start;
        Direction facing = face.getOpposite();
        var options = ServerOptions.get();
        boolean virtual = cache != null && options.virtualRoute();
        if (cache != null && cache.line != null) {
            Line bound = cache.line;
            cache.line = null;
            if (virtual && bound.valid(level, first, face, options)) {
                var end = level.getBlockEntity(bound.end);
                if (end instanceof Container target && !end.isRemoved() && end.getBlockState() == bound.terminal
                        && storage(target)) {
                    if (!deliver(source, target, bound.terminal, bound.output, bound.relays, bound.length, options)) {
                        return false;
                    }
                    cache.line = bound;
                    reused++;
                    return true;
                }
            }
        }
        var visited = virtual || options.relayIdle() > 1 ? new HopperBlockEntity[options.routeLimit()] : null;
        var states = virtual ? new BlockState[options.routeLimit()] : null;
        var cursor = options.routeLimit() > 15 ? new BlockPos.MutableBlockPos() : null;
        for (int i = 0; i <= options.routeLimit(); i++) {
            if (cache != null && options.routeCache() && i < cache.steps.length) pos = cache.next(i, pos, facing);
            else pos = cursor == null ? pos.relative(facing) : cursor.setWithOffset(pos, facing);
            if (pos.equals(start)) return false;
            int x = pos.getX() >> 4;
            int z = pos.getZ() >> 4;
            if (x != (start.getX() >> 4) || z != (start.getZ() >> 4)) {
                virtual = false;
                if (!options.crossChunks() || !(level instanceof ServerLevel server)
                        || !server.isPositionEntityTicking(pos)
                        || server.getChunkSource().getChunkNow(x, z) == null) return false;
            }
            var block = level.getBlockEntity(pos);
            if (block == null || block.isRemoved() || (i == 0 && block != first)) return false;
            var state = block.getBlockState();
            if (state.is(Blocks.HOPPER) && block.getClass() == HopperBlockEntity.class) {
                var relay = (HopperBlockEntity) block;
                if (!state.getValue(HopperBlock.ENABLED) || relay.getLootTable() != null || !relay.isEmpty()) return false;
                if (i == options.routeLimit()) return false;
                if (visited != null) visited[i] = relay;
                if (virtual) states[i] = state;
                facing = state.getValue(HopperBlock.FACING);
                continue;
            }
            if (!(block instanceof Container target) || !storage(target)) return false;
            Direction output = facing.getOpposite();
            if (!deliver(source, target, state, output, visited, i, options)) return false;
            if (virtual && i > 0) cache.line = new Line(options, face, visited, states, i, pos.immutable(), state, output);
            return true;
        }
        return false;
    }

    private static boolean deliver(HopperBlockEntity source, Container target, BlockState state, Direction output,
                                   HopperBlockEntity[] visited, int length, ServerPolicy options) {
        int amount;
        if (state.is(Blocks.BARREL)) amount = options.amount();
        else if (state.is(Blocks.CHEST) && state.getValue(ChestBlock.TYPE) == ChestType.SINGLE) {
            amount = options.chestAmount();
        } else return false;
        // A failed insertion restores its source before falling back to the physical first hop.
        for (int slot = 0; slot < source.getContainerSize(); slot++) {
            if (BarrelTransfer.push(source, target, output, slot, Math.min(amount, options.linkAmount()))) {
                if (options.relayIdle() > 1) {
                    for (int j = 0; j < length; j++) ((Relay) visited[j]).dust$traversed(options);
                }
                return true;
            }
        }
        return false;
    }
}
