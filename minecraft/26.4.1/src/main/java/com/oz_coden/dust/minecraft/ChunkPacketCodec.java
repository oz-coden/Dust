package com.oz_coden.dust.minecraft;

import com.oz_coden.dust.network.ChunkHistory;
import io.netty.buffer.Unpooled;
import net.minecraft.core.RegistryAccess;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.protocol.game.ClientboundLevelChunkWithLightPacket;

/** The Minecraft packet format is specific to this game version. */
public final class ChunkPacketCodec {
    private ChunkPacketCodec() {}

    public static byte[] encode(RegistryAccess access, ClientboundLevelChunkWithLightPacket packet) {
        var out = new RegistryFriendlyByteBuf(Unpooled.buffer(), access);
        try {
            ClientboundLevelChunkWithLightPacket.STREAM_CODEC.encode(out, packet);
            if (out.readableBytes() > ChunkHistory.MAX_PACKET) return null;
            var data = new byte[out.readableBytes()];
            out.readBytes(data);
            return data;
        } finally {
            out.release();
        }
    }

    public static ClientboundLevelChunkWithLightPacket decode(RegistryAccess access, byte[] data) {
        var in = new RegistryFriendlyByteBuf(Unpooled.wrappedBuffer(data), access);
        try {
            var packet = ClientboundLevelChunkWithLightPacket.STREAM_CODEC.decode(in);
            if (in.isReadable()) throw new IllegalArgumentException("Trailing chunk data");
            return packet;
        } finally {
            in.release();
        }
    }
}
