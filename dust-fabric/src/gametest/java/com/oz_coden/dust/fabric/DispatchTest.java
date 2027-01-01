package com.oz_coden.dust.fabric;

import com.oz_coden.dust.minecraft.LeafDistance;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.RandomSource;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.HopperBlock;
import net.minecraft.world.level.block.LeavesBlock;
import net.minecraft.world.level.block.entity.AbstractFurnaceBlockEntity;
import net.minecraft.world.level.block.entity.HopperBlockEntity;

/** Exercise the real block entity iterator, including wake-ups while dispatch is in progress. */
final class DispatchTest {
    private DispatchTest() {}

    static void check(GameTestHelper test, BlockPos p) {
        var level = test.getLevel();
        try {
            distance(test, level, p);
            for (var side : List.of(Direction.WEST, Direction.SOUTH, Direction.UP)) {
                for (boolean first : List.of(true, false)) {
                    int reference = transfer(test, level, p, side, first, false, false, false);
                    int ordered = transfer(test, level, p, side, first, true, false, false);
                    test.assertTrue(ordered == reference && reference == (first ? 1 : 0),
                            "Hopper order " + side + " first=" + first + " ref=" + reference + " ordered=" + ordered);
                    int local = transfer(test, level, p, side, first, true, false, true);
                    test.assertTrue(local == reference, "Local wake order " + side + " first=" + first);
                    int detached = transfer(test, level, p, side, first, true, true, false);
                    test.assertTrue(detached == 0, "Detached mode did not defer until next pass");
                }
            }
        } finally {
            ServerOptions.apply(List.of());
            level.removeBlock(p, false);
            for (var direction : Direction.values()) level.removeBlock(p.relative(direction), false);
        }
    }

    private static int progress(ServerLevel level, AbstractFurnaceBlockEntity furnace) {
        return furnace.saveWithFullMetadata(level.registryAccess()).getIntOr("cooking_time_spent", -1);
    }

    private static int transfer(GameTestHelper test, ServerLevel level, BlockPos p, Direction side,
                                boolean first, boolean sleep, boolean detach, boolean local) {
        ServerOptions.apply(List.of("sleep.furnace=" + sleep, "sleep.events=" + sleep, "sleep.detach=" + detach,
                "sleep.local=" + local));
        var pos = p.relative(side);
        var hopper = Blocks.HOPPER.defaultBlockState().setValue(HopperBlock.FACING, side.getOpposite());
        if (first) level.setBlock(pos, hopper, 2);
        level.setBlock(p, Blocks.FURNACE.defaultBlockState(), 2);
        if (!first) level.setBlock(pos, hopper, 2);
        var source = (HopperBlockEntity) level.getBlockEntity(pos);
        var furnace = (AbstractFurnaceBlockEntity) level.getBlockEntity(p);
        boolean input = side == Direction.UP;
        furnace.setItem(input ? 1 : 0, new ItemStack(input ? Items.COAL : Items.RAW_IRON));
        level.tickBlockEntities();
        test.assertTrue(MachineSleep.sleeping(furnace) == sleep, "Initial sleep");
        source.setItem(0, new ItemStack(input ? Items.RAW_IRON : Items.COAL));
        level.tickBlockEntities();
        test.assertTrue(source.isEmpty() && !MachineSleep.sleeping(furnace), "Transfer or wake failed");
        int value = progress(level, furnace);
        level.tickBlockEntities();
        test.assertTrue(progress(level, furnace) == value + 1, "Lost or duplicate furnace tick");
        level.removeBlock(pos, false);
        level.removeBlock(p, false);
        return value;
    }

    private static void distance(GameTestHelper test, ServerLevel level, BlockPos p) {
        var random = RandomSource.create(485);
        var leaf = Blocks.OAK_LEAVES.defaultBlockState().setValue(LeavesBlock.PERSISTENT, true);
        for (int n = 0; n < 64; n++) {
            for (var face : Direction.values()) {
                var neighbor = switch (random.nextInt(6)) {
                    case 0 -> Blocks.OAK_LOG.defaultBlockState();
                    case 1 -> Blocks.AIR.defaultBlockState();
                    case 2 -> Blocks.STONE.defaultBlockState();
                    default -> leaf.setValue(LeavesBlock.DISTANCE, random.nextInt(7) + 1);
                };
                level.setBlock(p.relative(face), neighbor, 18);
            }
            var state = leaf.setValue(LeavesBlock.DISTANCE, n % 7 + 1).setValue(LeavesBlock.WATERLOGGED, n % 2 == 0);
            ServerOptions.apply(List.of());
            level.setBlock(p, state, 18);
            var candidate = LeafDistance.resolve(state, level, p);
            state.tick(level, p, random);
            test.assertTrue(candidate != null && candidate == level.getBlockState(p), "Leaf stencil " + n);
            ServerOptions.apply(List.of("leaves.distance=true"));
            level.setBlock(p, state, 18);
            state.tick(level, p, random);
            test.assertTrue(level.getBlockState(p) == candidate, "Leaf dispatch " + n);
        }
        for (var d : Direction.values()) {
            var edge = p.relative(d, d.getAxisDirection() == Direction.AxisDirection.POSITIVE ? 7 : 8);
            test.assertTrue(LeafDistance.resolve(leaf, level, edge) == null, "Crossed a section edge");
            level.removeBlock(p.relative(d), false);
        }
        level.removeBlock(p, false);
    }
}
