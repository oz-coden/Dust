package com.oz_coden.dust.fabric;

import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.material.Fluids;

/** Exercises both sides of a vertical section seam, including the cursor epsilon. */
final class WaterBoundaryTest {
    private WaterBoundaryTest() {}

    static void check(GameTestHelper test, ServerLevel level, BlockPos anchor) {
        var p = new BlockPos(anchor.getX(), (anchor.getY() & ~15) + 15, anchor.getZ());
        var top = p.above();
        var previous = level.getBlockState(p);
        var ceiling = level.getBlockState(top);
        var side = level.getBlockState(top.east());
        var drain = level.getBlockState(p.east());
        var item = new ItemEntity(level, p.getX() + .5, p.getY() + .75, p.getZ() + .5,
                new ItemStack(Items.KELP), 0, 0, 0);
        try {
            level.setBlock(p, Blocks.WATER.defaultBlockState(), 2);
            level.setBlock(top, Blocks.STONE.defaultBlockState(), 2);
            for (int i = 0; i < 4; i++) level.tickNonPassenger(item);
            var cache = ((ItemSpace.Member) item).dust$space();
            var policy = ServerOptions.get().items();
            var box = item.getBoundingBox().deflate(1.0e-7);
            var hits = ItemSpace.wetHits();
            test.assertTrue(item.isInWater() && box.maxY < top.getY() && box.maxY + 1.0e-7 >= top.getY()
                    && cache.clear(level, item, box, policy) && cache.clear(level, item, box, policy)
                    && ItemSpace.wetHits() > hits && level.noBlockCollision(item, box, false), "Seam reuse");
            test.assertTrue(!cache.clear(level, item, box.move(0, 1.5e-7, 0), policy), "Ceiling penetration");
            test.assertTrue(!cache.clear(level, item, box.move(7, 0, 0), policy), "Horizontal edge");
            level.setBlock(top, Blocks.MOVING_PISTON.defaultBlockState(), 2);
            test.assertTrue(!cache.clear(level, item, box, policy), "Stale upper stamp");
            level.setBlock(top, Blocks.STONE.defaultBlockState(), 2);
            test.assertTrue(cache.clear(level, item, box, policy), "Restored ceiling");
            level.setBlock(p, Blocks.STONE.defaultBlockState(), 2);
            test.assertTrue(!cache.clear(level, item, box, policy), "Stale lower stamp");

            level.setBlock(top, Blocks.WATER.defaultBlockState(), 2);
            level.setBlock(top.east(), Blocks.AIR.defaultBlockState(), 2);
            level.setBlock(p.east(), Blocks.STONE.defaultBlockState(), 2);
            var flow = new WaterFlow();
            var state = level.getFluidState(top);
            var before = WaterFlow.hits();
            var original = flow.sample(level, top, state);
            test.assertTrue(original.equals(flow.sample(level, top, state))
                    && WaterFlow.hits() == before + 1, "Bottom cell miss");
            level.setBlock(p.east(), Blocks.WATER.defaultBlockState(), 2);
            var expected = state.getFlow(level, top);
            test.assertTrue(!original.equals(expected) && flow.sample(level, top, state).equals(expected)
                    && WaterFlow.hits() == before + 1, "Lower section changed flow");
            test.assertTrue(!WaterFlow.eligible(level, top, Fluids.LAVA.getSource())
                    && !WaterFlow.eligible(level, top.offset(7, 0, 0), state), "Unsupported fluid or edge");
            var cursor = top.mutable();
            var stable = flow.freeze(cursor);
            test.assertTrue(stable == flow.freeze(cursor) && stable.equals(top)
                    && flow.freeze(cursor.set(p)).equals(p) && stable.equals(top), "Mutable coordinate escaped");
        } finally {
            item.discard();
            level.setBlock(p.east(), drain, 2);
            level.setBlock(top.east(), side, 2);
            level.setBlock(top, ceiling, 2);
            level.setBlock(p, previous, 2);
        }
    }
}
