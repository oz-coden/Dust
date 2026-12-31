package com.oz_coden.dust.fabric.mixin;

import com.llamalad7.mixinextras.sugar.Local;
import com.oz_coden.dust.fabric.TerrainSender;
import net.minecraft.network.protocol.Packet;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.network.PlayerChunkSender;
import net.minecraft.server.network.ServerGamePacketListenerImpl;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyArg;

@Mixin(PlayerChunkSender.class)
abstract class TerrainSenderMixin {
    @ModifyArg(method = "sendChunk", index = 0, allow = 1, at = @At(value = "INVOKE",
            target = "Lnet/minecraft/server/network/ServerGamePacketListenerImpl;send(Lnet/minecraft/network/protocol/Packet;)V"))
    private static Packet<?> dust$terrain(Packet<?> packet, @Local(argsOnly = true) ServerGamePacketListenerImpl listener,
                                         @Local(argsOnly = true) ServerLevel level) {
        return TerrainSender.outbound(listener, level, packet);
    }
}
