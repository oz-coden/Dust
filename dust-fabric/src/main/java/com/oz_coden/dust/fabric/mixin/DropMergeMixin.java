package com.oz_coden.dust.fabric.mixin;

import com.llamalad7.mixinextras.injector.ModifyReturnValue;
import com.oz_coden.dust.fabric.ServerOptions;
import net.minecraft.world.entity.item.ItemEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Constant;
import org.spongepowered.asm.mixin.injection.ModifyConstant;

@Mixin(ItemEntity.class)
abstract class DropMergeMixin {
    // Retain vanilla's vertical range and search cadence. Changing horizontal reach is opt-in.
    @ModifyConstant(method = "mergeWithNeighbours", constant = @Constant(doubleValue = 0.5), require = 2, allow = 2)
    private double dust$radius(double radius) {
        return ((Object) this).getClass() == ItemEntity.class ? radius * ServerOptions.get().dropRange() : radius;
    }

    // Do not put different item types in the temporary result list. Vanilla still checks
    // components, owner, count, lifetime and pickup rules for the remaining candidates.
    @ModifyReturnValue(method = "lambda$mergeWithNeighbours$0", at = @At("RETURN"))
    private boolean dust$filter(boolean accepted, ItemEntity other) {
        if (!accepted || !ServerOptions.get().dropFilter()) return accepted;
        var self = (ItemEntity) (Object) this;
        return self.getClass() != ItemEntity.class || other.getClass() != ItemEntity.class
                || self.getItem().getItem() == other.getItem().getItem();
    }
}
