package com.oz_coden.dust.fabric.mixin;

import com.oz_coden.dust.fabric.TraceProfile;
import com.oz_coden.dust.monitor.TickTrace.Stage;
import net.minecraft.server.MinecraftServer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(MinecraftServer.class)
abstract class MinecraftServerTraceMixin {
    @Inject(method = "autoSave", at = @At("HEAD"))
    private void dust$enterAutosave(CallbackInfo ci) {
        TraceProfile.enter(Stage.AUTOSAVE);
    }

    @Inject(method = "autoSave", at = @At("RETURN"))
    private void dust$leaveAutosave(CallbackInfo ci) {
        TraceProfile.leave(Stage.AUTOSAVE);
    }

    @Inject(method = "tickConnection", at = @At("HEAD"))
    private void dust$enterConnection(CallbackInfo ci) {
        TraceProfile.enter(Stage.CONNECTION);
    }

    @Inject(method = "tickConnection", at = @At("RETURN"))
    private void dust$leaveConnection(CallbackInfo ci) {
        TraceProfile.leave(Stage.CONNECTION);
    }
}
