package com.oz_coden.dust.fabric.mixin;

import com.oz_coden.dust.fabric.ItemSleep;
import net.minecraft.world.entity.item.ItemEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;

@Mixin(ItemEntity.class)
abstract class ItemSleepMixin implements ItemSleep.Member {
    @Unique private ItemSleep dust$rest;

    @Override public ItemSleep dust$sleepState() {
        if (dust$rest == null) dust$rest = new ItemSleep();
        return dust$rest;
    }
}
