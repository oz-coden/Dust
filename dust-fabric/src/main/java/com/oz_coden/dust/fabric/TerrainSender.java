package com.oz_coden.dust.fabric;

import com.oz_coden.dust.minecraft.ChunkPacketCodec;
import com.oz_coden.dust.network.ChunkHistory;
import java.util.IdentityHashMap;
import net.fabricmc.fabric.api.networking.v1.ServerPlayConnectionEvents;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.network.protocol.Packet;
import net.minecraft.network.protocol.game.ClientboundLevelChunkWithLightPacket;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.network.ServerGamePacketListenerImpl;
import net.minecraft.world.level.ChunkPos;

/** Accessed on the dedicated server thread. Connections never share history. */
public final class TerrainSender {
    private static final IdentityHashMap<ServerGamePacketListenerImpl, TerrainSender> PEERS = new IdentityHashMap<>();
    private static long nextSession;
    private final long session = ++nextSession;
    private final ChunkHistory.Sender history;
    private boolean disabled;
    private long sent, refs;

    private TerrainSender(int mib) {
        var settings = ServerOptions.get().experiments();
        int initial = settings.automaticHistory() ? Math.min(settings.initialMiB(), mib) : mib;
        history = new ChunkHistory.Sender(initial << 20, mib << 20);
    }

    static void register() {
        TerrainChannel.register();
        ServerPlayConnectionEvents.DISCONNECT.register((handler, server) -> PEERS.remove(handler));
        ServerPlayNetworking.registerGlobalReceiver(TerrainChannel.Receipt.TYPE, (ack, context) -> {
            var connection = context.player().connection;
            var sender = PEERS.get(connection);
            if (sender == null || sender.disabled || ack.session() != sender.session) return;
            if (ack.revision() > 0) sender.history.acknowledge(ack.revision());
            else sender.retry(connection, -ack.revision());
        });
    }

    static void clear() { PEERS.clear(); }

    static String report() {
        long full = 0, refs = 0, used = 0;
        for (var peer : PEERS.values()) {
            full += peer.sent;
            refs += peer.refs;
            used += peer.history.retained();
        }
        return " wireFull=" + full + " wireRefs=" + refs + " wireBytes=" + used;
    }

    private void retry(ServerGamePacketListenerImpl connection, long revision) {
        var key = history.missing(revision);
        if (key == null) return;
        disabled = true;
        var player = connection.player;
        var level = player.level();
        var pos = ChunkPos.unpack(key.position());
        if (!key.dimension().equals(level.dimension().toString()) || !player.getChunkTrackingView().contains(pos)) return;
        var chunk = level.getChunkSource().getChunkNow(pos.x(), pos.z());
        if (chunk != null) {
            connection.send(new ClientboundLevelChunkWithLightPacket(chunk, level.getLightEngine(), null, null));
        }
    }

    public static Packet<?> outbound(ServerGamePacketListenerImpl connection, ServerLevel level, Packet<?> packet) {
        int limit = ServerOptions.get().terrainMiB();
        if (limit == 0 || !(packet instanceof ClientboundLevelChunkWithLightPacket chunk)
                || !level.getServer().isSameThread() || connection.player.level() != level
                || !ServerPlayNetworking.canSend(connection, TerrainChannel.Data.TYPE)) return packet;
        var peer = PEERS.computeIfAbsent(connection, ignored -> new TerrainSender(limit));
        if (peer.disabled) return packet;
        byte[] bytes;
        try {
            bytes = ChunkPacketCodec.encode(level.registryAccess(), chunk);
        } catch (RuntimeException incompatibleCodec) {
            peer.disabled = true;
            System.getLogger(TerrainSender.class.getName()).log(System.Logger.Level.WARNING,
                    "Disabling terrain replay for one connection after chunk encoding failed", incompatibleCodec);
            return packet;
        }
        if (bytes == null) return packet;
        var key = new ChunkHistory.Key(level.dimension().toString(), ChunkPos.pack(chunk.x(), chunk.z()));
        var frame = peer.history.offer(key, bytes);
        if (frame == null) return packet;
        if (frame.reference()) peer.refs++;
        else peer.sent++;
        return ServerPlayNetworking.createClientboundPacket(new TerrainChannel.Data(peer.session, frame));
    }
}
