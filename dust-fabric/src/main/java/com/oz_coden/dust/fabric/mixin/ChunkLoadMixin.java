package com.oz_coden.dust.fabric.mixin;

import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.llamalad7.mixinextras.sugar.Local;
import com.oz_coden.dust.fabric.ChunkLoads;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.Executor;
import java.util.function.Function;
import net.minecraft.server.level.ChunkMap;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.chunk.ChunkAccess;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Slice;

@Mixin(ChunkMap.class)
abstract class ChunkLoadMixin {
    private static final String APPLY_ASYNC = "Ljava/util/concurrent/CompletableFuture;thenApplyAsync("
            + "Ljava/util/function/Function;Ljava/util/concurrent/Executor;)Ljava/util/concurrent/CompletableFuture;";

    @WrapMethod(method = "scheduleChunkLoad")
    private CompletableFuture<ChunkAccess> dust$scope(ChunkPos pos, Operation<CompletableFuture<ChunkAccess>> original) {
        return ChunkLoads.schedule(pos, original);
    }

    @WrapOperation(method = "readChunk", at = @At(value = "INVOKE", target = APPLY_ASYNC), allow = 1)
    private CompletableFuture<?> dust$upgrade(CompletableFuture<?> source, Function<?, ?> mapper, Executor background,
                                              Operation<CompletableFuture<?>> original, @Local(argsOnly = true) ChunkPos pos) {
        return original.call(source, mapper, ChunkLoads.route(pos, false, source, background));
    }

    // Only the Optional mapping before POI prefetch. The later main-thread stage builds the chunk.
    @WrapOperation(method = "scheduleChunkLoad", at = @At(value = "INVOKE", target = APPLY_ASYNC), allow = 1,
            slice = @Slice(to = @At(value = "INVOKE", target = "Lnet/minecraft/world/entity/ai/village/poi/PoiManager;"
                    + "prefetch(II)Ljava/util/concurrent/CompletableFuture;")))
    private CompletableFuture<?> dust$parse(CompletableFuture<?> source, Function<?, ?> mapper, Executor background,
                                            Operation<CompletableFuture<?>> original, @Local(argsOnly = true) ChunkPos pos) {
        return original.call(source, mapper, ChunkLoads.route(pos, true, source, background));
    }
}
