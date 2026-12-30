package com.oz_coden.dust.fabric.mixin;

import com.oz_coden.dust.fabric.Livestock;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(LivingEntity.class)
abstract class PushMixin {
    @Inject(method = "pushEntities", at = @At("HEAD"), cancellable = true, allow = 1)
    private void dust$pause(CallbackInfo ci) {
        if ((Object) this instanceof Mob mob && Livestock.pausePush(mob)) ci.cancel();
    }
}
