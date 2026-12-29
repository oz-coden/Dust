package com.ozcoden.dust.fabric;

import com.mojang.authlib.GameProfile;
import io.netty.channel.embedded.EmbeddedChannel;
import it.unimi.dsi.fastutil.objects.ObjectArrayList;
import java.lang.management.ManagementFactory;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.function.Function;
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

final class SpawnTest {
    private SpawnTest() {}

    static void check(GameTestHelper test, Function<String, String> command) {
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
                if (i == 0) checkOrder(test, command, map, anchor, true);
            }
            var reference = checkOrder(test, command, map, anchor, true);
            measure(map, reference, command);

            // A different output collection can have arbitrary callbacks. Keep the original traversal.
            command.apply("spawning on");
            var other = new ArrayList<LevelChunk>();
            map.collectSpawningChunks(other);
            String state = command.apply("spawning");
            test.assertTrue(same(reference, other)
                    && state.matches(".*on [|] batches=0 checks=0 fallback=[1-9][0-9]* mismatches=0"), state);

            // Hold the candidate set fixed while varying the live position around the strict boundary.
            for (int i = 1; i < players.size(); i++) {
                players.get(i).setGameMode(GameType.SPECTATOR);
                test.assertTrue(players.get(i).isSpectator(), "Spectator mode did not take effect");
            }
            var first = players.getFirst();
            first.snapTo(x + 127.99, 100, z, 0, 0);
            checkOrder(test, command, map, anchor, true);
            first.snapTo(x + 128, 100, z, 0, 0);
            checkOrder(test, command, map, anchor, false);
            first.snapTo(x, 100, z, 0, 0);
            checkOrder(test, command, map, anchor, true);
            command.apply("reset");
            test.assertTrue(command.apply("spawning").endsWith("on | batches=0 checks=0 fallback=0 mismatches=0"),
                    "Spawn counters after reset");
        } finally {
            command.apply("spawning off");
            for (var player : players) server.getPlayerList().remove(player);
            for (var channel : channels) channel.finishAndReleaseAll();
        }
    }

    private static List<LevelChunk> checkOrder(GameTestHelper test, Function<String, String> command,
                                              ChunkMap map, ChunkPos anchor, boolean expected) {
        command.apply("spawning off");
        var reference = new ObjectArrayList<LevelChunk>();
        map.collectSpawningChunks(reference);
        test.assertTrue(reference.stream().anyMatch(c -> c.getPos().equals(anchor)) == expected,
                "Unexpected vanilla spawn candidate at " + anchor + " expected=" + expected + " count=" + reference.size());
        for (String mode : new String[]{"verify", "on"}) {
            command.apply("spawning " + mode);
            var actual = new ObjectArrayList<LevelChunk>();
            map.collectSpawningChunks(actual);
            String state = command.apply("spawning");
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

    private static void measure(ChunkMap map, List<LevelChunk> reference, Function<String, String> command) {
        if (!(ManagementFactory.getThreadMXBean() instanceof com.sun.management.ThreadMXBean bean)
                || !bean.isThreadAllocatedMemoryEnabled() || !bean.isThreadCpuTimeEnabled()) return;
        long id = Thread.currentThread().threadId();
        var chunks = new ObjectArrayList<LevelChunk>(reference.size());
        int count = 256;
        for (int pair = -6; pair < 8; pair++) {
            for (int run = 0; run < 2; run++) {
                String mode = ((pair + run) & 1) == 0 ? "off" : "on";
                command.apply("spawning " + mode);
                long bytes = bean.getThreadAllocatedBytes(id);
                long start = bean.getCurrentThreadCpuTime();
                for (int i = 0; i < count; i++) {
                    chunks.clear();
                    map.collectSpawningChunks(chunks);
                    if (!same(reference, chunks)) throw new AssertionError("Spawn chunk order");
                }
                long cpu = bean.getCurrentThreadCpuTime() - start;
                long allocated = bean.getThreadAllocatedBytes(id) - bytes;
                if (mode.equals("on") && !command.apply("spawning").matches(".*on [|] batches=" + count
                        + " checks=[1-9][0-9]* fallback=0 mismatches=0")) throw new AssertionError("Spawn batch count");
                if (pair >= 0) System.out.printf("Dust spawning size=%d pair=%d mode=%s count=%d cpuNs=%d bytes=%d%n",
                        reference.size(), pair, mode, count, cpu, allocated);
            }
        }
    }
}
