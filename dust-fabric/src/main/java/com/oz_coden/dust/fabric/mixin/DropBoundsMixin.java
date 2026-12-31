package com.oz_coden.dust.fabric.mixin;

import com.oz_coden.dust.fabric.DropIndex;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.AABB;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(Entity.class)
abstract class DropBoundsMixin {
    @Inject(method = "setBoundingBox", at = @At("HEAD"))
    private void dust$bounds(AABB next, CallbackInfo ci) {
        if ((Object) this instanceof DropIndex.Member item) item.dust$moved(((Entity) (Object) this).getBoundingBox(), next);
    }
}
