package com.oz_coden.dust.fabric.mixin;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.oz_coden.dust.fabric.RevisitCache;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.protocol.game.ClientboundLevelChunkPacketData;
import net.minecraft.world.level.chunk.LevelChunk;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(ClientboundLevelChunkPacketData.class)
abstract class RevisitMixin {
    @WrapOperation(method = "<init>(Lnet/minecraft/world/level/chunk/LevelChunk;)V", allow = 1,
            at = @At(value = "INVOKE", target = "Lnet/minecraft/network/protocol/game/"
                    + "ClientboundLevelChunkPacketData;extractChunkData(Lnet/minecraft/network/FriendlyByteBuf;"
                    + "Lnet/minecraft/world/level/chunk/LevelChunk;)V"))
    private void dust$write(FriendlyByteBuf out, LevelChunk chunk, Operation<Void> original) {
        RevisitCache.write(out, chunk, original);
    }
}
