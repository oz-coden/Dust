package com.oz_coden.dust.fabric.mixin;

import com.oz_coden.dust.fabric.TraceProfile;
import com.oz_coden.dust.monitor.TickTrace.Stage;
import it.unimi.dsi.fastutil.longs.LongSet;
import net.minecraft.server.network.PlayerChunkSender;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(PlayerChunkSender.class)
abstract class PlayerChunkSenderTraceMixin {
    @Shadow @Final private LongSet pendingChunks;

    @Inject(method = "sendNextChunks", at = @At("HEAD"))
    private void dust$enterSend(CallbackInfo ci) {
        if (TraceProfile.recording()) TraceProfile.beginSend(pendingChunks.size());
    }

    @Inject(method = "sendNextChunks", at = @At("RETURN"))
    private void dust$leaveSend(CallbackInfo ci) {
        TraceProfile.leave(Stage.SEND);
    }
}
