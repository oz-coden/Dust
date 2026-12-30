package com.oz_coden.dust.fabric.mixin;

import com.oz_coden.dust.fabric.RestingItems;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.AABB;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;

@Mixin(ItemEntity.class)
abstract class RestingItemMixin {
    @Redirect(method = "tick", allow = 1, at = @At(value = "INVOKE",
            target = "Lnet/minecraft/world/level/Level;noCollision(Lnet/minecraft/world/entity/Entity;"
                    + "Lnet/minecraft/world/phys/AABB;)Z"))
    private boolean dust$checkSpace(Level level, Entity entity, AABB box) {
        return RestingItems.noCollision(level, entity, box);
    }
}
