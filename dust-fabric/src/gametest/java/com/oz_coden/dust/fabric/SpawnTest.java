package com.oz_coden.dust.fabric;

import com.oz_coden.dust.server.FeatureTrial;
import com.oz_coden.dust.server.ServerFeature.Mode;
import com.mojang.authlib.GameProfile;
import io.netty.channel.embedded.EmbeddedChannel;
import it.unimi.dsi.fastutil.objects.ObjectArrayList;
import java.lang.management.ManagementFactory;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.network.Connection;
import net.minecraft.network.protocol.PacketFlow;
import net.minecraft.server.level.ChunkMap;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.network.CommonListenerCookie;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.chunk.LevelChunk;

/** The prototype is deliberately limited to the GameTest mod. */
final class SpawnTest {
    private static final FeatureTrial TRIAL = SpawnBatch.TRIAL;

    private static String report() { return TRIAL.modeName() + " | " + TRIAL.counters(); }

    private SpawnTest() {}

    static void check(GameTestHelper test) {
        var level = test.getLevel();
        var map = level.getChunkSource().chunkMap;
        var anchor = ChunkPos.containing(test.absolutePos(BlockPos.ZERO));
        double x = anchor.x() * 16 + 8;
        double z = anchor.z() * 16 + 8;
        var players = new ArrayList<ServerPlayer>();
        var channels = new ArrayList<EmbeddedChannel>();
        var server = level.getServer();
        try {
            for (int i = 0; i < 5; i++) {
                // The built-in mock always reports creative, including after a spectator switch.
                var profile = new GameProfile(UUID.randomUUID(), "dust-test-" + i);
                var cookie = CommonListenerCookie.createInitial(profile, false);
                var p = new ServerPlayer(server, level, profile, cookie.clientInformation());
                var connection = new Connection(PacketFlow.SERVERBOUND);
                channels.add(new EmbeddedChannel(connection));
                server.getPlayerList().placeNewPlayer(connection, p, cookie);
                players.add(p);
                p.setGameMode(GameType.CREATIVE);
                p.snapTo(x + i, 100, z, 0, 0);
                level.getChunkSource().move(p);
                if (i == 0) checkOrder(test, map, anchor, true);
            }
            var reference = checkOrder(test, map, anchor, true);
            measure(map, reference);

            // A different output collection can have arbitrary callbacks. Keep the original traversal.
            TRIAL.start(Mode.ON);
            var other = new ArrayList<LevelChunk>();
            map.collectSpawningChunks(other);
            String state = report();
            test.assertTrue(same(reference, other)
                    && state.matches(".*on [|] batches=0 checks=0 fallback=[1-9][0-9]* mismatches=0"), state);

            // Hold the candidate set fixed while varying the live position around the strict boundary.
            for (int i = 1; i < players.size(); i++) {
                players.get(i).setGameMode(GameType.SPECTATOR);
                test.assertTrue(players.get(i).isSpectator(), "Spectator mode did not take effect");
            }
            var first = players.getFirst();
            first.snapTo(x + 127.99, 100, z, 0, 0);
            checkOrder(test, map, anchor, true);
            first.snapTo(x + 128, 100, z, 0, 0);
            checkOrder(test, map, anchor, false);
            first.snapTo(x, 100, z, 0, 0);
            checkOrder(test, map, anchor, true);
            first.setGameMode(GameType.SPECTATOR);
            test.assertTrue(first.isSpectator(), "Last player still active");
            var spectators = new ObjectArrayList<LevelChunk>();
            map.collectSpawningChunks(spectators);
            test.assertTrue(spectators.isEmpty(), "A spectator admitted a candidate");
            first.setGameMode(GameType.CREATIVE);
            checkOrder(test, map, anchor, true);
            TRIAL.clear();
            test.assertTrue(report().endsWith("on | batches=0 checks=0 fallback=0 mismatches=0"),
                    "Spawn counters after reset");
        } finally {
            TRIAL.stop();
            for (var player : players) server.getPlayerList().remove(player);
            for (var channel : channels) channel.finishAndReleaseAll();
        }
    }

    private static List<LevelChunk> checkOrder(GameTestHelper test,
                                              ChunkMap map, ChunkPos anchor, boolean expected) {
        TRIAL.stop();
        var reference = new ObjectArrayList<LevelChunk>();
        map.collectSpawningChunks(reference);
        test.assertTrue(reference.stream().anyMatch(c -> c.getPos().equals(anchor)) == expected,
                "Unexpected vanilla spawn candidate at " + anchor + " expected=" + expected + " count=" + reference.size());
        for (String mode : new String[]{"verify", "on"}) {
            TRIAL.start(mode.equals("on") ? Mode.ON : Mode.VERIFY);
            var actual = new ObjectArrayList<LevelChunk>();
            map.collectSpawningChunks(actual);
            String state = report();
            test.assertTrue(same(reference, actual)
                    && state.matches(".*" + mode + " [|] batches=1 checks=[1-9][0-9]* fallback=0 mismatches=0"), state);
        }
        return reference;
    }

    private static boolean same(List<LevelChunk> a, List<LevelChunk> b) {
        if (a.size() != b.size()) return false;
        for (int i = 0; i < a.size(); i++) if (a.get(i) != b.get(i)) return false;
        return true;
    }

    private static void measure(ChunkMap map, List<LevelChunk> reference) {
        if (!(ManagementFactory.getThreadMXBean() instanceof com.sun.management.ThreadMXBean bean)
                || !bean.isThreadAllocatedMemoryEnabled() || !bean.isThreadCpuTimeEnabled()) return;
        long id = Thread.currentThread().threadId();
        var chunks = new ObjectArrayList<LevelChunk>(reference.size());
        int count = 256;
        for (int pair = -6; pair < 8; pair++) {
            for (int run = 0; run < 2; run++) {
                String mode = ((pair + run) & 1) == 0 ? "off" : "on";
                TRIAL.start(mode.equals("on") ? Mode.ON : Mode.OFF);
                long bytes = bean.getThreadAllocatedBytes(id);
                long start = bean.getCurrentThreadCpuTime();
                for (int i = 0; i < count; i++) {
                    chunks.clear();
                    map.collectSpawningChunks(chunks);
                    if (!same(reference, chunks)) throw new AssertionError("Spawn chunk order");
                }
                long cpu = bean.getCurrentThreadCpuTime() - start;
                long allocated = bean.getThreadAllocatedBytes(id) - bytes;
                if (mode.equals("on") && !report().matches(".*on [|] batches=" + count
                        + " checks=[1-9][0-9]* fallback=0 mismatches=0")) throw new AssertionError("Spawn batch count");
                if (pair >= 0) System.out.printf("Dust spawning size=%d pair=%d mode=%s count=%d cpuNs=%d bytes=%d%n",
                        reference.size(), pair, mode, count, cpu, allocated);
            }
        }
    }
}
