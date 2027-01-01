package com.oz_coden.dust.fabric;

import java.util.function.Function;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.Vec3;

final class RestingItemsTest {
    private RestingItemsTest() {}

    static void check(GameTestHelper test, Function<String, String> command) {
        var level = test.getLevel();
        var origin = test.absolutePos(BlockPos.ZERO);
        // Keep the fall clear of the GameTest enclosure even when its roof spans the chunk centre.
        var pos = new BlockPos((origin.getX() & ~15) + 8, (origin.getY() & ~15) + 40, (origin.getZ() & ~15) + 8);
        var floor = pos.below();
        var old = level.getBlockState(pos);
        var support = level.getBlockState(floor);
        var item = new ItemEntity(level, pos.getX() + .5, pos.getY(), pos.getZ() + .5,
                new ItemStack(Items.STONE, 64), 0, 0, 0);
        try {
            level.setBlockAndUpdate(floor, Blocks.STONE.defaultBlockState());
            level.setBlockAndUpdate(pos, Blocks.AIR.defaultBlockState());
            for (int i = 0; i < 8; i++) level.tickNonPassenger(item);
            var box = item.getBoundingBox().deflate(1.0e-7);
            test.assertTrue(RestingItems.clear(level, item, box), "Missing grounded case");
            test.assertTrue(!RestingItems.clear(level, item, box.move(.5, 0, 0)), "Spans two cells");
            test.assertTrue(!RestingItems.clear(level, item, box.move(7, 0, 0)), "Chunk edge");
            item.setDeltaMovement(.001, 0, 0);
            test.assertTrue(!RestingItems.clear(level, item, box), "Horizontal motion");
            item.setDeltaMovement(Vec3.ZERO);
            var cache = new ItemSpace();
            var policy = new com.oz_coden.dust.server.ServerPolicy.Items(1, true, true, true, 1, false);
            var far = pos.offset(-6, 0, -6);
            var saved = level.getBlockState(far);
            try {
                test.assertTrue(cache.clear(level, item, box, policy), "Initial cell proof");
                long before = ItemSpace.localHits();
                level.setBlockAndUpdate(far, Blocks.COBBLESTONE.defaultBlockState());
                test.assertTrue(cache.clear(level, item, box, policy) && ItemSpace.localHits() == before + 1,
                        "Unrelated write cleared local proof");
                level.setBlockAndUpdate(floor, Blocks.OAK_FENCE.defaultBlockState());
                test.assertTrue(!cache.clear(level, item, box, policy), "Stale support proof");
                level.setBlockAndUpdate(floor, Blocks.STONE.defaultBlockState());
            } finally {
                level.setBlockAndUpdate(far, saved);
            }
            command.apply("items verify");
            for (int i = 0; i < 64; i++) level.tickNonPassenger(item);
            var stats = command.apply("items");
            test.assertTrue(stats.endsWith("checks=64 clear=64 fallback=0 mismatches=0"), stats);
            for (String mode : new String[]{"verify", "on"}) {
                command.apply("items " + mode);
                for (var block : new net.minecraft.world.level.block.Block[]{
                        Blocks.AIR, Blocks.STONE, Blocks.WATER, Blocks.COBWEB, Blocks.AIR}) {
                    level.setBlockAndUpdate(pos, block.defaultBlockState());
                    test.assertTrue(RestingItems.clear(level, item, box) == (block == Blocks.AIR), "Stale cell");
                    test.assertTrue(RestingItems.noCollision(level, item, box) == level.noCollision(item, box),
                            "Changed collision result");
                }
                level.setBlockAndUpdate(floor, Blocks.OAK_FENCE.defaultBlockState());
                test.assertTrue(!RestingItems.clear(level, item, box), "Large neighbor shape");
                test.assertTrue(RestingItems.noCollision(level, item, box) == level.noCollision(item, box),
                        "Fence changed collision");
                level.setBlockAndUpdate(floor, Blocks.STONE.defaultBlockState());
                test.assertTrue(command.apply("items").endsWith("mismatches=0"), "Block mismatch");
            }
            level.setBlockAndUpdate(floor, Blocks.AIR.defaultBlockState());
            for (int i = 0; i < 8; i++) level.tickNonPassenger(item);
            test.assertTrue(item.getY() < pos.getY() && item.getAge() == 80, "Missing fall or age update");
            test.assertTrue(!RestingItems.clear(level, item, box), "Airborne item");
        } finally {
            command.apply("items off");
            item.discard();
            level.setBlockAndUpdate(pos, old);
            level.setBlockAndUpdate(floor, support);
        }
    }
}
