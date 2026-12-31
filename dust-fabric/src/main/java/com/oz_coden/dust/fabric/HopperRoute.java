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

/** Walk the live line on every push. Only the first 16 coordinates may be retained. */
public final class HopperRoute {
    public interface Relay {
        void dust$traversed(ServerPolicy options);
    }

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
        // Keep references on this stack only. A failed push must not put any relay to sleep.
        Relay[] visited = options.relayIdle() > 1 ? new Relay[options.routeLimit()] : null;
        var cursor = options.routeLimit() > 15 ? new BlockPos.MutableBlockPos() : null;
        for (int i = 0; i <= options.routeLimit(); i++) {
            if (cache != null && i < cache.steps.length) pos = cache.next(i, pos, facing);
            else pos = cursor == null ? pos.relative(facing) : cursor.setWithOffset(pos, facing);
            if (pos.equals(start)) return false;
            int x = pos.getX() >> 4;
            int z = pos.getZ() >> 4;
            if (x != (start.getX() >> 4) || z != (start.getZ() >> 4)) {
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
                if (visited != null) visited[i] = (Relay) relay;
                facing = state.getValue(HopperBlock.FACING);
                continue;
            }
            if (!(block instanceof Container target) || !storage(target)) return false;
            int amount;
            if (state.is(Blocks.BARREL)) amount = options.amount();
            else if (state.is(Blocks.CHEST) && state.getValue(ChestBlock.TYPE) == ChestType.SINGLE) {
                amount = options.chestAmount();
            } else return false;
            // A failed insertion restores its source before falling back to the physical first hop.
            for (int slot = 0; slot < source.getContainerSize(); slot++) {
                if (BarrelTransfer.push(source, target, facing.getOpposite(), slot,
                        Math.min(amount, options.linkAmount()))) {
                    if (visited != null) {
                        for (int j = 0; j < i; j++) visited[j].dust$traversed(options);
                    }
                    return true;
                }
            }
            return false;
        }
        return false;
    }
}
