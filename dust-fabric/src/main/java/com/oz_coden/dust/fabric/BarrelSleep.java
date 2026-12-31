package com.oz_coden.dust.fabric;

import com.oz_coden.dust.server.ServerPolicy;
import net.minecraft.core.BlockPos;
import net.minecraft.world.Container;
import net.minecraft.world.RandomizableContainer;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.ChestBlock;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.ChestBlockEntity;
import net.minecraft.world.level.block.entity.TrappedChestBlockEntity;
import net.minecraft.world.level.block.entity.ShulkerBoxBlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.ChestType;
import net.minecraft.world.level.block.entity.BarrelBlockEntity;

/** One empty storage block directly above the hopper, in the same chunk. */
public final class BarrelSleep {

    private BlockEntity source;
    private BlockState state;
    private Object token;
    private ServerPolicy policy;
    private int remaining;
    private boolean skip;

    public boolean observe(Level level, BlockPos pos, ServerPolicy options) {
        skip = false;
        if (source != null && !source.isRemoved() && policy == options) {
            if (remaining > 0 && source.getBlockState() == state && token == ((InventoryWatch.Changes) source).dust$stamp()
                    && ((RandomizableContainer) source).getLootTable() == null) {
                remaining--;
                skip = true;
                return true;
            }
        }
        source = null;
        var above = level.getBlockEntity(pos.above());
        if (above == null || above.isRemoved()) return false;
        var type = above.getClass();
        if (type == BarrelBlockEntity.class) {
            if (!options.wake()) return false;
        } else {
            if (!options.storageSleep()) return false;
            if (type == ChestBlockEntity.class || type == TrappedChestBlockEntity.class) {
                if (above.getBlockState().getValue(ChestBlock.TYPE) != ChestType.SINGLE) return false;
            } else if (type != ShulkerBoxBlockEntity.class) return false;
        }
        // A dirty or nonempty source must bypass both polling delays.
        if (((RandomizableContainer) above).getLootTable() == null && ((Container) above).isEmpty()) {
            source = above;
            state = above.getBlockState();
            policy = options;
            token = ((InventoryWatch.Changes) above).dust$stamp();
            remaining = 63;
        }
        return true;
    }

    public boolean skip() { return skip; }
}
