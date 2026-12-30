package com.oz_coden.dust.fabric.mixin;

import com.oz_coden.dust.fabric.EntityCadence;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Entity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(ServerLevel.class)
abstract class DecorationMixin {
    @Inject(method = "tickNonPassenger", at = @At("HEAD"), cancellable = true, allow = 1)
    private void dust$pause(Entity entity, CallbackInfo ci) {
        if (EntityCadence.pauseDecoration((ServerLevel) (Object) this, entity)) ci.cancel();
    }
}
