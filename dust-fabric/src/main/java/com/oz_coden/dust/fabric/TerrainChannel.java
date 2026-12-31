package com.oz_coden.dust.fabric;

import com.oz_coden.dust.network.ChunkHistory;
import io.netty.buffer.Unpooled;
import net.fabricmc.fabric.api.networking.v1.PayloadTypeRegistry;
import net.minecraft.core.RegistryAccess;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.network.protocol.game.ClientboundLevelChunkWithLightPacket;
import net.minecraft.resources.Identifier;

/** Play-only extension for complete chunk packets, including light and block entity updates. */
public final class TerrainChannel {
    private TerrainChannel() {}

    public record Data(long session, ChunkHistory.Frame frame) implements CustomPacketPayload {
        public static final Type<Data> TYPE = new Type<>(Identifier.fromNamespaceAndPath("oz_coden_dust", "chunk_v1"));
        public static final StreamCodec<RegistryFriendlyByteBuf, Data> CODEC = StreamCodec.of((out, data) -> {
            out.writeLong(data.session);
            out.writeLong(data.frame.revision());
            out.writeLong(data.frame.oldest());
            out.writeByteArray(data.frame.body());
        }, in -> new Data(in.readLong(), new ChunkHistory.Frame(in.readLong(), in.readLong(),
                in.readByteArray(ChunkHistory.MAX_PACKET))));
        @Override public Type<Data> type() { return TYPE; }
    }

    public record Receipt(long session, long revision) implements CustomPacketPayload {
        public static final Type<Receipt> TYPE = new Type<>(Identifier.fromNamespaceAndPath("oz_coden_dust", "receipt_v1"));
        @Override public Type<Receipt> type() { return TYPE; }
    }

    public static void register() {
        PayloadTypeRegistry.clientboundPlay().register(Data.TYPE, Data.CODEC);
        PayloadTypeRegistry.serverboundPlay().register(Receipt.TYPE, StreamCodec.of((out, ack) -> {
            out.writeLong(ack.session);
            out.writeLong(ack.revision);
        }, in -> new Receipt(in.readLong(), in.readLong())));
    }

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
