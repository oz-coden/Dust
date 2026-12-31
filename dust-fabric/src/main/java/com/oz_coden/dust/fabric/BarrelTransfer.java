package com.oz_coden.dust.fabric;

import net.minecraft.core.Direction;
import net.minecraft.world.CompoundContainer;
import net.minecraft.world.Container;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.ChestBlock;
import net.minecraft.world.level.block.entity.BarrelBlockEntity;
import net.minecraft.world.level.block.entity.ChestBlockEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.entity.HopperBlockEntity;

/** One source slot per supported transfer. Unknown destinations keep their original transfer protocol. */
public final class BarrelTransfer {
    private BarrelTransfer() {}

    public static int limit(Level level, HopperBlockEntity hopper, Container destination, Direction face) {
        var options = ServerOptions.get();
        if (destination.getClass() == HopperBlockEntity.class) return options.linkAmount();
        if (destination.getClass() == BarrelBlockEntity.class) return options.amount();
        if (options.chestAmount() == 1) return 1;
        var pos = hopper.getBlockPos().relative(face.getOpposite());
        var state = level.getBlockState(pos);
        if (!state.is(Blocks.CHEST)) return 1;
        var first = level.getBlockEntity(pos);
        if (first == null || first.getClass() != ChestBlockEntity.class) return 1;
        if (destination == first) return options.chestAmount();
        if (destination.getClass() != CompoundContainer.class) return 1;
        var pair = (CompoundContainer) destination;
        var other = level.getBlockEntity(pos.relative(ChestBlock.getConnectedDirection(state)));
        if (other == null || other.getClass() != ChestBlockEntity.class
                || !pair.contains((Container) first) || !pair.contains((Container) other)) return 1;
        return options.chestAmount();
    }

    public static boolean push(Container source, Container destination, Direction face, int slot, int limit) {
        ItemStack stack = source.getItem(slot);
        int before = stack.getCount();
        if (stack.isEmpty()) return false;
        int count = Math.min(limit, before);
        ItemStack removed = source.removeItem(slot, count);
        ItemStack rest = HopperBlockEntity.addItem(source, destination, removed, face);
        int accepted = count - rest.getCount();
        // Vanilla's single-item rollback would restore the entire stack on partial insertion.
        if (!rest.isEmpty()) {
            if (before == count) source.setItem(slot, rest);
            else stack.grow(rest.getCount());
        }
        if (accepted == 0) return false;
        // A pull has no face. Its source needs an explicit change notification.
        if (face == null) source.setChanged();
        else destination.setChanged();
        return true;
    }
}
