package com.oz_coden.dust.fabric.mixin;

import com.oz_coden.dust.fabric.ChunkProfile;
import java.util.Set;
import net.minecraft.server.level.ChunkHolder;
import net.minecraft.server.level.DistanceManager;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(DistanceManager.class)
abstract class HolderTimingMixin {
    @Shadow @Final protected Set<ChunkHolder> chunksToUpdateFutures;

    // The two passes touch the same set. Measure the pair once, inside the non-empty branch.
    @Inject(method = "updateChunkFutures", at = @At(value = "INVOKE", ordinal = 0,
            target = "Ljava/util/Set;iterator()Ljava/util/Iterator;"))
    private void dust$beforeUpdates(CallbackInfoReturnable<Boolean> ci) {
        var phases = ChunkProfile.serverPhases();
        if (phases != null) phases.beginHolders(chunksToUpdateFutures.size(), System.nanoTime());
    }

    @Inject(method = "updateChunkFutures", at = @At(value = "INVOKE", target = "Ljava/util/Set;clear()V"))
    private void dust$afterUpdates(CallbackInfoReturnable<Boolean> ci) {
        var phases = ChunkProfile.serverPhases();
        if (phases != null) phases.endHolders(System.nanoTime());
    }
}
