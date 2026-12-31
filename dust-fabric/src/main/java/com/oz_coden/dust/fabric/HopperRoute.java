package com.oz_coden.dust.fabric;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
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

/** Bypass up to 15 empty relays. Cache only coordinates, never inventories, stacks or permissions. */
public final class HopperRoute {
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
        for (int i = 0; i < 16; i++) {
            pos = cache == null ? pos.relative(facing) : cache.next(i, pos, facing);
            if ((pos.getX() >> 4) != (start.getX() >> 4) || (pos.getZ() >> 4) != (start.getZ() >> 4)
                    || pos.equals(start)) return false;
            var block = level.getBlockEntity(pos);
            if (block == null || block.isRemoved() || (i == 0 && block != first)) return false;
            var state = block.getBlockState();
            if (state.is(Blocks.HOPPER) && block.getClass() == HopperBlockEntity.class) {
                var relay = (HopperBlockEntity) block;
                if (!state.getValue(HopperBlock.ENABLED) || relay.getLootTable() != null || !relay.isEmpty()) return false;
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
                        Math.min(amount, options.linkAmount()))) return true;
            }
            return false;
        }
        return false;
    }
}
