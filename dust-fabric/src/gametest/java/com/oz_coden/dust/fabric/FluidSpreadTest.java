package com.oz_coden.dust.fabric;

import com.oz_coden.dust.fabric.testmixin.SpreadAccess;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.material.Fluids;

final class FluidSpreadTest {
    private FluidSpreadTest() {}

    static void check(GameTestHelper test) {
        var level = test.getLevel();
        var origin = test.absolutePos(BlockPos.ZERO);
        var center = new BlockPos((origin.getX() & ~15) + 8, origin.getY() + 85, (origin.getZ() & ~15) + 8);
        Map<BlockPos, BlockState> old = new LinkedHashMap<>();
        try {
            for (int x = -5; x <= 5; x++) for (int z = -5; z <= 5; z++) {
                var pos = center.offset(x, 0, z);
                old.put(pos, level.getBlockState(pos));
                old.put(pos.below(), level.getBlockState(pos.below()));
                level.setBlock(pos, Blocks.AIR.defaultBlockState(), 2);
                level.setBlock(pos.below(), Blocks.STONE.defaultBlockState(), 2);
            }
            for (var type : List.of(Fluids.WATER, Fluids.LAVA)) {
                var access = (SpreadAccess) type;
                var source = type.getSource().createLegacyBlock();
                level.setBlock(center, source, 2);
                for (int mask = 0; mask < 16; mask++) {
                    int bit = 1;
                    for (var side : Direction.Plane.HORIZONTAL) {
                        level.setBlock(center.relative(side, 2).below(),
                                ((mask & bit) == 0 ? Blocks.STONE : Blocks.AIR).defaultBlockState(), 2);
                        bit <<= 1;
                    }
                    FluidPositions.configure(false);
                    var expected = access.dust$spread(level, center, source);
                    test.assertTrue(!expected.isEmpty(), "Empty fluid fixture");
                    ServerOptions.apply(List.of("fluids.positions=true"));
                    for (int i = 0; i < 2; i++) {
                        var actual = access.dust$spread(level, center, source);
                        test.assertTrue(expected.equals(actual) && List.copyOf(expected.keySet()).equals(List.copyOf(actual.keySet())),
                                "Changed spread or direction order");
                    }
                    test.assertTrue(FluidPositions.hits() > 0, "No reuse on spread");
                }
            }
            var start = new BlockPos(-1, -64, -17);
            for (var pos : List.of(start, start.above(), start.east(16), start.south(16), start.mutable())) {
                for (var side : Direction.values()) {
                    test.assertTrue(FluidPositions.step(pos, side).equals(pos.relative(side)), "Position alias");
                }
            }
        } finally {
            ServerOptions.apply(List.of());
            old.forEach((pos, state) -> level.setBlock(pos, state, 2));
        }
        test.assertTrue(FluidPositions.hits() == 0, "Pool survived reload");
    }
}
