package com.oz_coden.dust.fabric;

import com.oz_coden.dust.server.ServerFeature;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.Vec3;

final class ItemSleepTest {
    private ItemSleepTest() {}

    static void check(GameTestHelper test) {
        var level = test.getLevel();
        var origin = test.absolutePos(BlockPos.ZERO);
        var pos = new BlockPos((origin.getX() & ~15) + 8, (origin.getY() & ~15) + 72, (origin.getZ() & ~15) + 8);
        var chunk = level.getChunkAt(pos);
        var section = chunk.getSection(chunk.getSectionIndex(pos.getY()));
        var stamps = (com.oz_coden.dust.minecraft.SectionStamp) section;
        var stone = Blocks.STONE.defaultBlockState();
        var original = section.getBlockState(8, 8, 3);
        var whole = stamps.dust$stamp();
        var inner = stamps.dust$restStamp(8, 8, 8);
        try {
            section.setBlockState(8, 8, 3, stone);
            test.assertTrue(stamps.dust$stamp() != whole && stamps.dust$restStamp(8, 8, 8) == inner,
                    "Unrelated write must affect only the global proof");
        } finally {
            section.setBlockState(8, 8, 3, original);
        }
        for (int x = 7; x <= 9; x++) for (int y = 6; y <= 9; y++) for (int z = 7; z <= 9; z++) {
            var token = stamps.dust$restStamp(8, 8, 8);
            var state = section.setBlockState(x, y, z, stone);
            try {
                test.assertTrue(stamps.dust$restStamp(8, 8, 8) != token, "Missed neighboring write");
            } finally {
                section.setBlockState(x, y, z, state);
            }
        }
        var beforePalette = stamps.dust$restStamp(8, 8, 8);
        section.getStates();
        test.assertTrue(stamps.dust$restStamp(8, 8, 8) != beforePalette, "Palette exposure");
        var old = level.getBlockState(pos);
        var floor = level.getBlockState(pos.below());
        var item = new ItemEntity(level, pos.getX() + .5, pos.getY(), pos.getZ() + .5,
                new ItemStack(Items.STONE, 64), 0, 0, 0);
        try {
            var full = ServerOptions.parse(List.of("preset=full"));
            test.assertTrue(full.enabled().size() == ServerFeature.values().length
                    && full.items().sleep() && full.machines().local(), "Full preset");
            var changed = ServerOptions.parse(List.of("preset=full", "feature.pacing=false", "sleep.events=false"));
            test.assertTrue(!changed.enabled().contains("pacing") && !changed.machines().local(), "Full overrides");
            ServerOptions.apply(List.of("preset=full"));
            for (var key : full.enabled()) {
                test.assertTrue(ServerFeatures.status("").contains(" | " + key + "=on"), "Missing full feature " + key);
            }
            level.setBlock(pos, Blocks.AIR.defaultBlockState(), 2);
            level.setBlock(pos.below(), Blocks.STONE.defaultBlockState(), 2);
            item.setPickUpDelay(8);
            for (int i = 1; i <= 48; i++) {
                level.tickNonPassenger(item);
                test.assertTrue(item.getAge() == i && item.hasPickUpDelay() == (i < 8)
                        && item.getY() == pos.getY() && item.onGround(), "Stationary physics and lifetime");
            }
            test.assertTrue(ItemSleep.dryHits() > 0 && ItemSleep.floorHits() > 0, "Sleep not exercised");
            item.setDeltaMovement(.01, 0, 0);
            test.assertTrue(!ItemSleep.dry(item, item.getFluidInteractionBox()), "Horizontal impulse");
            item.setDeltaMovement(Vec3.ZERO);
            level.setBlock(pos, Blocks.WATER.defaultBlockState(), 2);
            level.tickNonPassenger(item);
            test.assertTrue(item.isInWater() && ItemSleep.wakes() > 0, "Water did not wake item");
            level.setBlock(pos, Blocks.AIR.defaultBlockState(), 2);
            item.setPos(pos.getX() + .5, pos.getY(), pos.getZ() + .5);
            item.setDeltaMovement(Vec3.ZERO);
            for (int i = 0; i < 12; i++) level.tickNonPassenger(item);
            long before = ItemSleep.wakes();
            level.setBlock(pos.below(), Blocks.AIR.defaultBlockState(), 2);
            for (int i = 0; i < 5; i++) level.tickNonPassenger(item);
            test.assertTrue(item.getY() < pos.getY() && ItemSleep.wakes() > before, "Removed floor");
            item.makeFakeItem();
            level.tickNonPassenger(item);
            test.assertTrue(item.isRemoved(), "Lifetime");
        } finally {
            item.discard();
            ServerOptions.apply(List.of());
            level.setBlock(pos, old, 2);
            level.setBlock(pos.below(), floor, 2);
        }
        test.assertTrue(ItemSleep.dryHits() == 0 && !ServerOptions.get().items().sleep(), "Sleep reset");
    }
}
