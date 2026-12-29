package com.oz_coden.dust.fabric.mixin;

import com.llamalad7.mixinextras.sugar.Share;
import com.llamalad7.mixinextras.sugar.ref.LocalRef;
import com.oz_coden.dust.fabric.ChunkProfile;
import com.oz_coden.dust.monitor.ChunkTimings.Mark;
import java.util.concurrent.CompletableFuture;
import net.minecraft.server.level.ChunkMap;
import net.minecraft.server.level.GenerationChunkHolder;
import net.minecraft.util.StaticCache2D;
import net.minecraft.world.level.chunk.ChunkAccess;
import net.minecraft.world.level.chunk.status.ChunkStep;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(ChunkMap.class)
abstract class ChunkStepMixin {
    @Inject(method = "applyStep", at = @At("HEAD"))
    private void dust$start(CallbackInfoReturnable<CompletableFuture<ChunkAccess>> callback,
                            @Share("step") LocalRef<Mark> mark) {
        mark.set(ChunkProfile.begin());
    }

    @Inject(method = "applyStep", at = @At("RETURN"))
    private void dust$end(GenerationChunkHolder holder, ChunkStep step, StaticCache2D<GenerationChunkHolder> cache,
                          CallbackInfoReturnable<CompletableFuture<ChunkAccess>> callback,
                          @Share("step") LocalRef<Mark> mark) {
        ChunkProfile.followStep(mark.get(), step, callback.getReturnValue());
    }
}
