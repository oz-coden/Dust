package com.oz_coden.dust.fabric.mixin;

import com.oz_coden.dust.fabric.TraceProfile;
import com.oz_coden.dust.monitor.TickTrace.Stage;
import it.unimi.dsi.fastutil.longs.LongSet;
import net.minecraft.server.level.ChunkMap;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(ChunkMap.class)
abstract class ChunkMapTraceMixin {
    @Shadow @Final private LongSet chunksToEagerlySave;

    @Inject(method = "tick()V", at = @At("HEAD"))
    private void dust$enterTracking(CallbackInfo ci) {
        TraceProfile.enter(Stage.TRACKING);
    }

    @Inject(method = "tick()V", at = @At("RETURN"))
    private void dust$leaveTracking(CallbackInfo ci) {
        TraceProfile.leave(Stage.TRACKING);
    }

    @Inject(method = "processUnloads", at = @At("HEAD"))
    private void dust$enterUnload(CallbackInfo ci) {
        TraceProfile.enter(Stage.UNLOAD);
    }

    @Inject(method = "processUnloads", at = @At("RETURN"))
    private void dust$leaveUnload(CallbackInfo ci) {
        TraceProfile.leave(Stage.UNLOAD);
    }

    @Inject(method = "saveChunksEagerly", at = @At("HEAD"))
    private void dust$enterEagerSave(CallbackInfo ci) {
        if (TraceProfile.recording()) TraceProfile.beginSave(chunksToEagerlySave.size());
    }

    @Inject(method = "saveChunksEagerly", at = @At("RETURN"))
    private void dust$leaveEagerSave(CallbackInfo ci) {
        TraceProfile.leave(Stage.EAGER_SAVE);
    }
}
