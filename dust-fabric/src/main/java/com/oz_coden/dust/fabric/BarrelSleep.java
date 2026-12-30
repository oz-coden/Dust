package com.oz_coden.dust.fabric;

import com.oz_coden.dust.server.ServerPolicy;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.entity.BarrelBlockEntity;

/** An empty hopper watches only the barrel directly above it, in the same chunk. */
public final class BarrelSleep {
    public interface Changes {
        int dust$changes();
    }

    private BarrelBlockEntity source;
    private ServerPolicy policy;
    private int changes;
    private int remaining;
    private boolean skip;

    public boolean observe(Level level, BlockPos pos, ServerPolicy options) {
        skip = false;
        if (source != null && !source.isRemoved() && policy == options) {
            if (remaining > 0 && changes == ((Changes) source).dust$changes()) {
                remaining--;
                skip = true;
                return true;
            }
        }
        source = null;
        var above = level.getBlockEntity(pos.above());
        if (above == null || above.getClass() != BarrelBlockEntity.class) return false;
        var barrel = (BarrelBlockEntity) above;
        // A dirty or nonempty barrel must bypass the polling delay even if idle > 1.
        if (barrel.getLootTable() == null && barrel.isEmpty()) {
            source = barrel;
            policy = options;
            changes = ((Changes) barrel).dust$changes();
            remaining = 63;
        }
        return true;
    }

    public boolean skip() { return skip; }
}
