package com.oz_coden.dust.fabric;

import net.minecraft.core.Direction;
import net.minecraft.world.Container;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.entity.HopperBlockEntity;

/** One source slot per successful push. Unknown destinations keep their original transfer protocol. */
public final class BarrelTransfer {
    private BarrelTransfer() {}

    public static boolean push(HopperBlockEntity hopper, Container destination, Direction face, int slot, int limit) {
        ItemStack stack = hopper.getItem(slot);
        int before = stack.getCount();
        if (stack.isEmpty()) return false;
        int count = Math.min(limit, before);
        ItemStack removed = hopper.removeItem(slot, count);
        ItemStack rest = HopperBlockEntity.addItem(hopper, destination, removed, face);
        int accepted = count - rest.getCount();
        // Vanilla's single-item rollback would restore the entire stack on partial insertion.
        if (!rest.isEmpty()) {
            if (before == count) hopper.setItem(slot, rest);
            else stack.grow(rest.getCount());
        }
        if (accepted == 0) return false;
        destination.setChanged();
        return true;
    }
}
