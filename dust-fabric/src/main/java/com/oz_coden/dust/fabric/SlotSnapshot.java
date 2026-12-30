package com.oz_coden.dust.fabric;

import com.google.common.base.Supplier;
import net.minecraft.world.item.ItemStack;

/** One lazy snapshot shared by a menu's local and remote checks for a single slot. */
public final class SlotSnapshot implements Supplier<ItemStack> {
    private Supplier<ItemStack> source;
    private ItemStack snapshot;

    public SlotSnapshot(Supplier<ItemStack> source) {
        this.source = source;
    }

    @Override
    public synchronized ItemStack get() {
        if (source != null) {
            // Clear only after a successful copy. A failed request may be retried.
            snapshot = source.get();
            source = null;
        }
        return snapshot;
    }
}
