package com.oz_coden.dust.fabric;

import com.oz_coden.dust.fabric.testmixin.AutosaveAccess;
import com.oz_coden.dust.fabric.testmixin.EagerAccess;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.function.Function;
import java.util.stream.Collectors;
import java.util.stream.IntStream;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.level.chunk.storage.SerializableChunkData;

@SuppressWarnings("removal")
final class SaveTest {
    private SaveTest() {}

    static void check(GameTestHelper test, Function<String, String> command) {
        checkWindow(test, command);
        var level = test.getLevel();
        var server = level.getServer();
        var access = (EagerAccess) level.getChunkSource().chunkMap;
        var center = ChunkPos.containing(test.absolutePos(BlockPos.ZERO));
        var chunks = new ArrayList<LevelChunk>();
        for (int i = 0; i < 12; i++) {
            chunks.add(level.getChunk(center.x() + i % 4 - 2, center.z() + i / 4 - 1));
        }
        var players = new ArrayList<ServerPlayer>();
        try {
            for (int i = 0; i < 5; i++) players.add(test.makeMockServerPlayerInLevel());
            test.assertTrue(command.apply("timings autosave").contains("waiting"), "Failed to arm");
            test.assertTrue(command.apply("timings stop").contains("stopped"), "Cannot cancel");
            command.apply("timings autosave");
            command.apply("reset");
            test.assertTrue(command.apply("timings").contains("stopped"), "Armed after reset");
            for (String mode : new String[]{"off", "observe", "on", "interrupt"}) {
                boolean interrupt = mode.equals("interrupt");
                boolean paced = interrupt || mode.equals("on");
                level.getChunkSource().save(true);
                ((AutosaveAccess) server).dust$autosave();
                command.apply("pacing " + (paced ? "on" : mode));
                var state = (switch (mode) {
                    case "off" -> Blocks.EMERALD_BLOCK;
                    case "on" -> Blocks.IRON_BLOCK;
                    case "interrupt" -> Blocks.DIAMOND_BLOCK;
                    default -> Blocks.GOLD_BLOCK;
                }).defaultBlockState();
                for (var chunk : chunks) {
                    chunk.setBlockState(marker(chunk), state, 0);
                    chunk.markUnsaved();
                }
                var sizes = new ArrayList<Integer>();
                if (!mode.equals("off")) test.assertTrue(access.dust$queue().size() == 12,
                        "Unexpected eager queue size " + access.dust$queue().size());
                access.dust$tick(() -> false);
                test.assertTrue(chunks.stream().allMatch(LevelChunk::isUnsaved), "Budget ignored");
                for (int i = 0; i < 4; i++) {
                    int before = (int) chunks.stream().filter(LevelChunk::isUnsaved).count();
                    access.dust$tick(() -> true);
                    int after = (int) chunks.stream().filter(LevelChunk::isUnsaved).count();
                    sizes.add(before - after);
                    if (interrupt || after == 0) break;
                }
                String counters = command.apply("pacing");
                System.out.println("Dust batches " + mode + " " + sizes + " " + counters);
                var expected = interrupt ? List.of(5) : paced ? List.of(5, 5, 2) : List.of(12);
                test.assertTrue(expected.equals(sizes), sizes + " " + counters);
                String totals = switch (mode) {
                    case "off" -> "saves=0 peak=0";
                    case "observe" -> "saves=12 peak=12";
                    case "interrupt" -> "saves=5 peak=5";
                    default -> "saves=12 peak=5";
                };
                test.assertTrue(counters.endsWith(totals), counters);
                test.assertTrue(command.apply("timings autosave").contains("waiting"), "Not armed");
                ((AutosaveAccess) server).dust$autosave();
                String result = command.apply("timings");
                test.assertTrue(result.startsWith("Dust | timings stopped"), result);
                System.out.println("Dust save trial " + mode + "\n" + result);
                for (String row : new String[]{"autosave n=1 ", "save_everything n=1 ", "save_players n=1 ",
                        "save_player n=5 ", "player_data n=5 ", "player_stats n=5 ", "player_advancements n=5 ",
                        "save_worlds n=1 "}) {
                    test.assertTrue(result.contains("\n" + row), row + result);
                }
                test.assertTrue(chunks.stream().noneMatch(LevelChunk::isUnsaved), "Autosave left dirty chunks");
                level.getChunkSource().save(true);
                for (var chunk : chunks) {
                    var tag = level.getChunkSource().chunkMap.read(chunk.getPos()).join().orElseThrow();
                    var data = SerializableChunkData.parse(level, level.palettedContainerFactory(), tag);
                    int y = marker(chunk).getY();
                    test.assertTrue(data != null && data.sectionData().stream().anyMatch(section ->
                            section.y() == (y >> 4) && section.chunkSection() != null
                            && section.chunkSection().getBlockState(7, y & 15, 8) == state), "Wrong saved block");
                }
            }
        } finally {
            command.apply("pacing off");
            for (var player : players) server.getPlayerList().remove(player);
            command.apply("reset");
        }
    }

    private static void checkWindow(GameTestHelper test, Function<String, String> command) {
        command.apply("pacing on");
        var window = new SavePacing.Window();
        int[] queues = {5, 6, 20, 12, 12, 12, 21, 12};
        int[] limits = {20, 5, 5, 5, 20, 5, 20, 5};
        for (int i = 0; i < queues.length; i++) {
            Set<Integer> queue = IntStream.range(0, queues[i]).boxed().collect(Collectors.toSet());
            var pass = (SavePacing.Pass) window.tag(() -> true);
            test.assertTrue(pass.limit(window, queue, 20) == 20, "Limit before first success");
            pass.saved();
            queue.clear();
            test.assertTrue(pass.limit(window, queue, 20) == limits[i], "Unexpected cap at " + i);
            test.assertTrue(pass.limit(window, queue, 20) == limits[i], "Changed cap within a pass");
        }
        test.assertTrue(command.apply("pacing").contains("limited=5 recovery=1"), "Recovery counter");
        command.apply("pacing off");
    }

    private static BlockPos marker(LevelChunk chunk) {
        var pos = chunk.getPos();
        return new BlockPos(pos.x() * 16 + 7, chunk.getMinY() + 20, pos.z() * 16 + 8);
    }
}
