package com.oz_coden.dust.fabric;

import java.util.Set;
import net.minecraft.server.level.ServerPlayer;

/** One call to collectSpawningChunks. Retain player references only for this synchronous traversal. */
public final class SpawnBatch {
    public static final MobTrial TRIAL = new MobTrial("spawning", "batches", "checks");
    private static final int MAX_PLAYERS = 8;
    private final ServerPlayer[] players;
    private final MobTrial.Session owner;
    private int checks;

    private SpawnBatch(MobTrial.Session owner, ServerPlayer[] players) {
        this.owner = owner;
        this.players = players;
    }

    public static SpawnBatch capture(MobTrial.Session owner, Set<ServerPlayer> players) {
        int size = players.size();
        if (size < 1 || size > MAX_PLAYERS) return null;
        return new SpawnBatch(owner, players.toArray(new ServerPlayer[size]));
    }

    public boolean accepts(MobTrial.Session session, int size) {
        return session == owner && players.length == size;
    }

    public ServerPlayer[] nextCheck() {
        checks++;
        return players;
    }

    public void finish() {
        owner.record(checks);
    }
}
