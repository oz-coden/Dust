package com.oz_coden.dust.fabric.mixin;

import com.oz_coden.dust.fabric.ItemCandidates;
import net.minecraft.world.entity.item.ItemEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;

/** A counter, never a reference to the section or its other members. */
@Mixin(ItemEntity.class)
abstract class ItemDensityMixin implements ItemCandidates.Member {
    @Unique private ItemCandidates.Density dust$density;

    @Override public void dust$attach(ItemCandidates.Density density) { dust$density = density; }
    @Override public boolean dust$sparse(int minimum) {
        return dust$density == null || dust$density.count < minimum;
    }
}
