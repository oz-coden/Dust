package com.oz_coden.dust.fabric;

import com.oz_coden.dust.network.ChunkHistory;
import io.netty.buffer.Unpooled;
import java.util.Arrays;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.protocol.game.ClientboundLevelChunkWithLightPacket;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.crafting.CraftingInput;
import net.minecraft.world.item.crafting.RecipeType;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.LeavesBlock;

final class ReplayChecks {
    private ReplayChecks() {}

    static void check(GameTestHelper test) {
        var level = test.getLevel();
        var pos = test.absolutePos(BlockPos.ZERO).above(87);
        try {
            var manager = level.getServer().getRecipeManager();
            var inputs = List.of(
                    CraftingInput.of(1, 1, List.of(new ItemStack(Items.OAK_LOG))),
                    CraftingInput.of(1, 1, List.of(new ItemStack(Items.BIRCH_LOG, 4))),
                    CraftingInput.of(1, 1, List.of(new ItemStack(Items.DIAMOND))),
                    CraftingInput.of(1, 1, List.of(new ItemStack(Items.DIAMOND_BLOCK))),
                    CraftingInput.of(1, 2, List.of(new ItemStack(Items.OAK_PLANKS), new ItemStack(Items.OAK_PLANKS))));
            var expected = inputs.stream().map(i -> manager.getRecipeFor(RecipeType.CRAFTING, i, level)).toList();
            ServerOptions.apply(List.of("recipes.single=true", "leaves.fast=true", "leaves.perTick=1"));
            for (int n = 0; n < 4; n++) {
                for (int i = 0; i < inputs.size(); i++) {
                    test.assertTrue(manager.getRecipeFor(RecipeType.CRAFTING, inputs.get(i), level)
                            .equals(expected.get(i)), "recipe priority " + i);
                }
            }
            test.assertTrue(SingleRecipes.hits() >= 12, "expected repeated one-slot recipe hits");
            wire(test, level, pos);
            var leaf = Blocks.OAK_LEAVES.defaultBlockState().setValue(LeavesBlock.DISTANCE, 1);
            for (int i = 0; i < 3; i++) {
                var p = pos.above(i * 3);
                level.setBlock(p, leaf, 2);
                leaf.tick(level, p, level.getRandom());
                test.assertTrue(level.isEmptyBlock(p) == (i == 0), "leaf budget");
            }
            level.setBlock(pos.above(3), Blocks.STONE.defaultBlockState(), 2);
            LeafBudget.begin();
            test.assertTrue(level.getBlockState(pos.above(3)).is(Blocks.STONE), "replacement leaf");
            LeafBudget.begin();
            test.assertTrue(level.isEmptyBlock(pos.above(6)), "deferred decay");
        } finally {
            for (int i = 0; i < 3; i++) level.removeBlock(pos.above(i * 3), false);
            ServerOptions.apply(List.of());
        }
    }

    private static void wire(GameTestHelper test, ServerLevel level, BlockPos pos) {
        var chunk = level.getChunkAt(pos);
        var packet = new ClientboundLevelChunkWithLightPacket(chunk, level.getLightEngine(), null, null);
        var data = TerrainChannel.encode(level.registryAccess(), packet);
        var tx = new ChunkHistory.Sender(4 << 20);
        var rx = new ChunkHistory.Receiver();
        var key = new ChunkHistory.Key("test", 1);
        for (int i = 0; i < 2; i++) {
            var frame = tx.offer(key, data);
            var buf = new RegistryFriendlyByteBuf(Unpooled.buffer(), level.registryAccess());
            try {
                TerrainChannel.Data.CODEC.encode(buf, new TerrainChannel.Data(1, frame));
                var copy = TerrainChannel.Data.CODEC.decode(buf).frame();
                var bytes = rx.accept(copy);
                var decoded = TerrainChannel.decode(level.registryAccess(), bytes);
                var actual = decoded.chunkData().getReadBuffer();
                var expected = packet.chunkData().getReadBuffer();
                try {
                    test.assertTrue(!buf.isReadable() && copy.reference() == (i == 1)
                            && Arrays.equals(bytes, data) && decoded.x() == packet.x() && decoded.z() == packet.z()
                            && actual.equals(expected), "chunk wire");
                } finally {
                    actual.release();
                    expected.release();
                }
                tx.acknowledge(frame.revision());
            } finally {
                buf.release();
            }
        }
    }
}
