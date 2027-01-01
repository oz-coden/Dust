package com.oz_coden.dust.fabric.mixin;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.llamalad7.mixinextras.sugar.Local;
import com.oz_coden.dust.fabric.ChunkSelection;
import it.unimi.dsi.fastutil.longs.LongSet;
import java.util.List;
import java.util.stream.Collector;
import net.minecraft.server.level.ChunkMap;
import net.minecraft.world.level.chunk.LevelChunk;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;
import java.util.stream.Stream;
import net.minecraft.server.network.PlayerChunkSender;
import net.minecraft.world.level.ChunkPos;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(PlayerChunkSender.class)
abstract class ChunkSelectionMixin {
    @Shadow @Final private LongSet pendingChunks;

    @Shadow @Final private boolean memoryConnection;
    @Shadow private float batchQuota;

    @ModifyExpressionValue(method = "collectChunksToSend", require = 1, allow = 1,
            at = @At(value = "INVOKE", target = "Lnet/minecraft/util/Mth;floor(F)I"))
    private int dust$limit(int requested) {
        return ChunkSelection.quota(requested, memoryConnection, pendingChunks.size());
    }

    @Inject(method = "collectChunksToSend", at = @At("HEAD"), cancellable = true)
    private void dust$small(ChunkMap map, ChunkPos center, CallbackInfoReturnable<List<LevelChunk>> ci) {
        // A capped remote batch must follow vanilla's partial-queue branch.
        if (ChunkSelection.exceedsLimit(memoryConnection, pendingChunks.size())) return;
        var ready = ChunkSelection.small(pendingChunks, batchQuota, map, center);
        if (ready != null) ci.setReturnValue(ready);
    }

    @WrapOperation(method = "collectChunksToSend", at = @At(value = "INVOKE",
            target = "Ljava/util/stream/Stream;collect(Ljava/util/stream/Collector;)Ljava/lang/Object;"))
    private Object dust$select(Stream<Long> source, Collector<Long, ?, ?> least, Operation<Object> original,
                               @Local(argsOnly = true) ChunkPos center, @Local int quota) {
        return ChunkSelection.collect(pendingChunks, quota, center, source, least, original);
    }
}
