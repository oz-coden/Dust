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
