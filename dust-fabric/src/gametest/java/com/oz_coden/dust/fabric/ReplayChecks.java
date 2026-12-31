package com.oz_coden.dust.fabric;

import com.oz_coden.dust.minecraft.ChunkPacketCodec;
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
            var patterns = new java.util.ArrayList<>(inputs);
            for (var item : List.of(Items.OAK_PLANKS, Items.BIRCH_PLANKS, Items.COBBLESTONE)) {
                for (boolean reverse : List.of(true, false)) {
                    var wood = new ItemStack(item);
                    var stick = new ItemStack(Items.STICK);
                    var left = reverse ? stick : wood;
                    var right = reverse ? wood : stick;
                    patterns.add(CraftingInput.of(2, 3, List.of(wood, wood, left, right,
                            reverse ? stick : ItemStack.EMPTY, reverse ? ItemStack.EMPTY : stick)));
                }
            }
            patterns.add(CraftingInput.of(2, 1, List.of(new ItemStack(Items.FLINT), new ItemStack(Items.IRON_INGOT))));
            patterns.add(CraftingInput.of(2, 1, List.of(new ItemStack(Items.IRON_INGOT), new ItemStack(Items.FLINT))));
            patterns.add(CraftingInput.of(2, 1, List.of(new ItemStack(Items.OAK_PLANKS), new ItemStack(Items.OAK_PLANKS))));
            patterns.add(CraftingInput.of(2, 2, java.util.Collections.nCopies(4, new ItemStack(Items.OAK_PLANKS))));
            patterns.add(CraftingInput.of(3, 3, java.util.Collections.nCopies(9, new ItemStack(Items.IRON_INGOT))));
            var expected = patterns.stream().map(i -> manager.getRecipeFor(RecipeType.CRAFTING, i, level)).toList();
            ServerOptions.apply(List.of("recipes.single=true", "recipes.grid=true", "leaves.fast=true", "leaves.perTick=1"));
            for (int n = 0; n < 4; n++) {
                for (int i = 0; i < patterns.size(); i++) {
                    test.assertTrue(manager.getRecipeFor(RecipeType.CRAFTING, patterns.get(i), level)
                            .equals(expected.get(i)), "recipe priority " + i);
                }
            }
            test.assertTrue(FabricRecipes.hits() >= 12, "expected repeated one-slot recipe hits");
            test.assertTrue(expected.get(5).isPresent() && expected.get(5).equals(expected.get(6)),
                    "mirrored axe fixture");
            test.assertTrue(FabricRecipes.gridHits() >= (patterns.size() - 4) * 3, "grid cache did not run");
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
        var data = ChunkPacketCodec.encode(level.registryAccess(), packet);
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
                var decoded = ChunkPacketCodec.decode(level.registryAccess(), bytes);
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
