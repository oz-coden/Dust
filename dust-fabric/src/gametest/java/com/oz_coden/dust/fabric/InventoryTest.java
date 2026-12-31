package com.oz_coden.dust.fabric;

import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.Container;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.ChestBlock;
import net.minecraft.world.level.block.HopperBlock;
import net.minecraft.world.level.block.entity.HopperBlockEntity;
import net.minecraft.world.level.block.state.properties.ChestType;

final class InventoryTest {
    private InventoryTest() {}

    static void check(ServerLevel level, BlockPos p) {
        ServerOptions.apply(List.of("hopper.sources=true", "hopper.full=true"));
        var storageOnly = ServerOptions.get();
        ServerOptions.apply(List.of("hopper.sources=true", "hopper.full=true", "hopper.machines=true"));
        try {
            for (var block : List.of(Blocks.BARREL, Blocks.CHEST, Blocks.TRAPPED_CHEST, Blocks.SHULKER_BOX,
                    Blocks.DISPENSER, Blocks.DROPPER, Blocks.HOPPER, Blocks.FURNACE, Blocks.SMOKER,
                    Blocks.BLAST_FURNACE, Blocks.BREWING_STAND, Blocks.CRAFTER, Blocks.JUKEBOX,
                    Blocks.DECORATED_POT, Blocks.CHISELED_BOOKSHELF, Blocks.OAK_SHELF)) {
                level.setBlock(p, block.defaultBlockState(), 2);
                var c = (Container) level.getBlockEntity(p);
                var w = new InventoryWatch();
                var options = ServerOptions.get();
                if (block == Blocks.FURNACE && w.prepare(c, Direction.DOWN, storageOnly))
                    throw new AssertionError("machine opt-in");
                if (c == null || !w.prepare(c, Direction.DOWN, options)) throw new AssertionError(block);
                w.remember(c);
                if (!w.hit(c, Direction.DOWN, options) || w.hit(c, Direction.UP, options))
                    throw new AssertionError("face " + block);
                c.setChanged();
                if (w.hit(c, Direction.DOWN, options)) throw new AssertionError("dirty " + block);
                level.setBlock(p, Blocks.AIR.defaultBlockState(), 2);
            }
            for (boolean full : new boolean[]{false, true}) for (boolean other : new boolean[]{true, false}) {
                var q = full ? p.below() : p.above();
                var state = Blocks.HOPPER.defaultBlockState().setValue(HopperBlock.FACING, Direction.DOWN);
                var chest = Blocks.CHEST.defaultBlockState().setValue(ChestBlock.FACING, Direction.NORTH);
                level.setBlock(q.east(), chest.setValue(ChestBlock.TYPE, ChestType.RIGHT), 2);
                level.setBlock(q, chest.setValue(ChestBlock.TYPE, ChestType.LEFT), 2);
                level.setBlock(p, state, 2);
                var hopper = (HopperBlockEntity) level.getBlockEntity(p);
                var pair = ChestBlock.getContainer((ChestBlock) Blocks.CHEST, level.getBlockState(q), level, q, true);
                if (pair == null || pair.getContainerSize() != 54) throw new AssertionError("pair");
                if (full) {
                    hopper.setItem(0, new ItemStack(Items.STONE));
                    for (int i = 0; i < 54; i++) pair.setItem(i, new ItemStack(Items.STONE, 64));
                }
                for (int i = 0; i < 6; i++) HopperBlockEntity.pushItemsTick(level, p, state, hopper);
                var half = (Container) level.getBlockEntity(other ? q.east() : q);
                half.setItem(0, new ItemStack(Items.STONE, full ? 63 : 1));
                HopperBlockEntity.pushItemsTick(level, p, state, hopper);
                if (hopper.isEmpty() != full || half.getItem(0).getCount() != (full ? 64 : 0))
                    throw new AssertionError("double chest wake " + full + "/" + other);
                pair.clearContent();
                hopper.clearContent();
                level.setBlock(p, Blocks.AIR.defaultBlockState(), 2);
                level.setBlock(q, Blocks.AIR.defaultBlockState(), 2);
                level.setBlock(q.east(), Blocks.AIR.defaultBlockState(), 2);
            }
        } finally {
            ServerOptions.apply(List.of());
        }
    }
}
