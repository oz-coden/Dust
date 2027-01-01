package com.oz_coden.dust.fabric.mixin;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import com.oz_coden.dust.fabric.ItemSleep;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityFluidInteraction;
import net.minecraft.world.phys.AABB;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(EntityFluidInteraction.class)
abstract class DryItemMixin {
    // The original tracker cleanup precedes this call. Null is the native empty-query path.
    @ModifyExpressionValue(method = "update", allow = 1, at = @At(value = "INVOKE",
            target = "Lnet/minecraft/world/entity/Entity;getFluidInteractionBox()Lnet/minecraft/world/phys/AABB;"))
    private AABB dust$dry(AABB box, Entity entity, boolean pushed) {
        return ItemSleep.dry(entity, box) ? null : box;
    }
}
