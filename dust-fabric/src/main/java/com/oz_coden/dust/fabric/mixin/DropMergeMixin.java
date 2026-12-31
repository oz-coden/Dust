package com.oz_coden.dust.fabric.mixin;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import com.llamalad7.mixinextras.injector.ModifyReturnValue;
import com.oz_coden.dust.fabric.DropDensity;
import com.oz_coden.dust.fabric.ServerOptions;
import java.util.List;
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

    @ModifyExpressionValue(method = "mergeWithNeighbours", allow = 1, at = @At(value = "INVOKE",
            target = "Lnet/minecraft/world/level/Level;getEntitiesOfClass(Ljava/lang/Class;"
                    + "Lnet/minecraft/world/phys/AABB;Ljava/util/function/Predicate;)Ljava/util/List;"))
    private List<ItemEntity> dust$adapt(List<ItemEntity> found) {
        var policy = ServerOptions.get();
        if (!policy.adaptiveDrops() || policy.dropRange() == 1 || found.isEmpty()) return found;
        return DropDensity.limit((ItemEntity) (Object) this, found, policy);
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
