package com.oz_coden.dust.fabric.mixin;

import com.oz_coden.dust.fabric.TraceProfile;
import com.oz_coden.dust.monitor.TickTrace.Stage;
import net.minecraft.server.level.ServerChunkCache;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(ServerChunkCache.class)
abstract class ServerChunkCacheTraceMixin {
    @Inject(method = "tick", at = @At("HEAD"))
    private void dust$enterChunks(CallbackInfo ci) {
        TraceProfile.enter(Stage.CHUNKS);
    }

    @Inject(method = "tick", at = @At("RETURN"))
    private void dust$leaveChunks(CallbackInfo ci) {
        TraceProfile.leave(Stage.CHUNKS);
    }

    @Inject(method = "runDistanceManagerUpdates", at = @At("HEAD"))
    private void dust$enterDistance(CallbackInfoReturnable<Boolean> ci) {
        TraceProfile.enter(Stage.DISTANCE);
    }

    @Inject(method = "runDistanceManagerUpdates", at = @At("RETURN"))
    private void dust$leaveDistance(CallbackInfoReturnable<Boolean> ci) {
        TraceProfile.leave(Stage.DISTANCE);
    }

    @Inject(method = "tickChunks()V", at = @At("HEAD"))
    private void dust$enterSimulation(CallbackInfo ci) {
        TraceProfile.enter(Stage.SIMULATION);
    }

    @Inject(method = "tickChunks()V", at = @At("RETURN"))
    private void dust$leaveSimulation(CallbackInfo ci) {
        TraceProfile.leave(Stage.SIMULATION);
    }

    @Inject(method = "broadcastChangedChunks", at = @At("HEAD"))
    private void dust$enterBroadcast(CallbackInfo ci) {
        TraceProfile.enter(Stage.BROADCAST);
    }

    @Inject(method = "broadcastChangedChunks", at = @At("RETURN"))
    private void dust$leaveBroadcast(CallbackInfo ci) {
        TraceProfile.leave(Stage.BROADCAST);
    }
}
