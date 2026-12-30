package com.oz_coden.dust.fabric.mixin;

import com.oz_coden.dust.fabric.TraceProfile;
import com.oz_coden.dust.monitor.TickTrace.Stage;
import net.minecraft.world.level.entity.EntityTickList;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(EntityTickList.class)
abstract class EntityTickListTraceMixin {
    @Inject(method = "forEach", at = @At("HEAD"))
    private void dust$enterEntities(CallbackInfo ci) {
        TraceProfile.enter(Stage.ENTITIES);
    }

    @Inject(method = "forEach", at = @At("RETURN"))
    private void dust$leaveEntities(CallbackInfo ci) {
        TraceProfile.leave(Stage.ENTITIES);
    }
}
