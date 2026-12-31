package com.oz_coden.dust.fabric.client;

import com.oz_coden.dust.minecraft.ChunkPacketCodec;
import com.oz_coden.dust.fabric.TerrainChannel;
import com.oz_coden.dust.network.ChunkHistory;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayConnectionEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.minecraft.client.multiplayer.ClientPacketListener;

/** Opt in explicitly. The normal play listener still installs every reconstructed chunk. */
final class TerrainReceiver {
    private static ClientPacketListener owner;
    private static ChunkHistory.Receiver history;
    private static long session;

    private TerrainReceiver() {}

    static void register() {
        if (!Boolean.getBoolean("dust.terrain")) return;
        TerrainChannel.register();
        ClientPlayConnectionEvents.DISCONNECT.register((listener, client) -> {
            if (owner == listener) {
                history = null;
                owner = null;
            }
        });
        ClientPlayNetworking.registerGlobalReceiver(TerrainChannel.Data.TYPE, (data, context) -> {
            var listener = context.player().connection;
            if (listener != context.client().getConnection()) return;
            if (listener != owner || session != data.session()) {
                owner = listener;
                session = data.session();
                history = new ChunkHistory.Receiver();
            }
            var frame = data.frame();
            var bytes = history.accept(frame);
            if (bytes != null) {
                listener.handleLevelChunkWithLight(ChunkPacketCodec.decode(listener.registryAccess(), bytes));
                if (frame.reference()) return;
            }
            context.responseSender().sendPacket(new TerrainChannel.Receipt(session,
                    bytes == null ? -frame.revision() : frame.revision()));
        });
    }
}
