package com.oz_coden.dust.fabric.mixin;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.oz_coden.dust.fabric.ChunkRanges;
import java.util.List;
import java.util.concurrent.CompletableFuture;
import net.minecraft.server.level.ChunkMap;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(ChunkMap.class)
abstract class RangeMixin {
    @WrapOperation(method = "getChunkRangeFuture", allow = 1, at = @At(value = "INVOKE",
            target = "Lnet/minecraft/util/Util;sequence(Ljava/util/List;)Ljava/util/concurrent/CompletableFuture;"))
    private <T> CompletableFuture<List<T>> dust$range(List<? extends CompletableFuture<T>> requests,
                                                       Operation<CompletableFuture<List<T>>> original) {
        return ChunkRanges.collect(requests, original);
    }
}
