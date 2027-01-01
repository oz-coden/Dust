package com.oz_coden.dust.fabric;

import com.oz_coden.dust.server.IndexBuffers;
import java.util.Arrays;
import java.util.function.UnaryOperator;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.chunk.PalettedContainer;

final class PackingTest {
    private PackingTest() {}

    static void check(GameTestHelper test, UnaryOperator<String> command) {
        var buffers = new IndexBuffers();
        buffers.recycle(new int[IndexBuffers.LENGTH]);
        test.assertTrue(buffers.poll() != null && buffers.poll() == null, "Non-exclusive buffer");

        var factory = test.getLevel().palettedContainerFactory();
        var strategy = factory.blockStatesStrategy();
        var codec = factory.blockStatesContainerCodec();
        try {
            for (int size : new int[]{2, 16, 17, 256, 257, 1024, 4096}) {
                var mixed = new PalettedContainer<>(Blocks.AIR.defaultBlockState(), strategy);
                for (int i = 0; i < 4096; i++) {
                    int index = (i * 127 + 9) % size;
                    mixed.set(i & 15, i >> 8, (i >> 4) & 15, Block.stateById(index));
                }
                command.apply("packing off");
                var reference = new CompoundTag();
                reference.store("mixed", codec, mixed);
                var vanilla = mixed.pack(strategy);
                test.assertTrue(vanilla.paletteEntries().size() == size, "Palette width " + size);
                long[] words = vanilla.storage().orElseThrow().toArray();
                for (String mode : new String[]{"verify", "on"}) {
                    command.apply("uniform on");
                    command.apply("packing " + mode);
                    var first = mixed.pack(strategy);
                    var changed = mixed.copy();
                    changed.set(0, 0, 0, Blocks.GOLD_BLOCK.defaultBlockState());
                    changed.pack(strategy);
                    factory.createForBlockStates().pack(strategy);
                    var actual = new CompoundTag();
                    actual.store("mixed", codec, mixed);
                    test.assertTrue(reference.equals(actual) && first.paletteEntries().equals(vanilla.paletteEntries())
                            && Arrays.equals(words, first.storage().orElseThrow().toArray()), "Changed saved " + size);
                    String report = command.apply("packing");
                    test.assertTrue(report.contains("sections=3 ") && !report.contains("reused=0 ")
                            && report.endsWith("mismatches=0"), report);
                }
            }
            var level = test.getLevel();
            for (String mode : new String[]{"verify", "on"}) {
                command.apply("navigation " + mode);
                level.sendBlockUpdated(test.absolutePos(BlockPos.ZERO), Blocks.AIR.defaultBlockState(),
                        Blocks.STONE.defaultBlockState(), 3);
                String result = command.apply("navigation");
                test.assertTrue(result.contains("empty=1 ") && result.endsWith("mismatches=0"), result);
            }
        } finally {
            command.apply("uniform off");
            command.apply("packing off");
            command.apply("navigation off");
        }
    }
}
