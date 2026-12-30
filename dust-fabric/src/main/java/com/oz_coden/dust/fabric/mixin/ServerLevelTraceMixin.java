package com.oz_coden.dust.fabric.mixin;

import com.oz_coden.dust.fabric.TraceProfile;
import com.oz_coden.dust.monitor.TickTrace.Stage;
import net.minecraft.server.level.ServerLevel;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(ServerLevel.class)
abstract class ServerLevelTraceMixin {
    @Inject(method = "tick", at = @At("HEAD"))
    private void dust$enterLevel(CallbackInfo ci) {
        TraceProfile.enter(Stage.LEVEL);
    }

    @Inject(method = "tick", at = @At("RETURN"))
    private void dust$leaveLevel(CallbackInfo ci) {
        TraceProfile.leave(Stage.LEVEL);
    }
}
