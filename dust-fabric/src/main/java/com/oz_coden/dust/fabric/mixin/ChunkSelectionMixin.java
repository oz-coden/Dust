package com.oz_coden.dust.fabric.mixin;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.llamalad7.mixinextras.sugar.Local;
import com.oz_coden.dust.fabric.ChunkSelection;
import it.unimi.dsi.fastutil.longs.LongSet;
import java.util.stream.Collector;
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

    @WrapOperation(method = "collectChunksToSend", at = @At(value = "INVOKE",
            target = "Ljava/util/stream/Stream;collect(Ljava/util/stream/Collector;)Ljava/lang/Object;"))
    private Object dust$select(Stream<Long> source, Collector<Long, ?, ?> least, Operation<Object> original,
                               @Local(argsOnly = true) ChunkPos center, @Local int quota) {
        return ChunkSelection.collect(pendingChunks, quota, center, source, least, original);
    }
}
