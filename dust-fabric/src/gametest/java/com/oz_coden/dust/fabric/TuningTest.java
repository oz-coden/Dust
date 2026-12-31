package com.oz_coden.dust.fabric;

import com.oz_coden.dust.server.FeatureTrial;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.Container;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.CropBlock;
import net.minecraft.world.level.block.FarmlandBlock;
import net.minecraft.world.level.block.HopperBlock;
import net.minecraft.world.level.block.entity.HopperBlockEntity;
import net.minecraft.world.level.block.state.BlockState;

public final class TuningTest {
    private TuningTest() {}

    private static void require(boolean pass, String message) {
        if (!pass) throw new AssertionError(message);
    }

    public static void check(GameTestHelper test) {
        var origin = test.absolutePos(BlockPos.ZERO);
        var p = new BlockPos((origin.getX() & ~15) + 8, (origin.getY() & ~15) + 72, (origin.getZ() & ~15) + 8);
        var level = test.getLevel();
        try {
            ServerOptions.apply(List.of("preset=performance", "feature.slots=false", "priority=cpu"));
            require(FeatureTrial.SLOTS.active() == null && FeatureTrial.CANDIDATES.active() == null
                    && ServerOptions.get().mixedLimit() == 8 && ServerOptions.get().amount() == 1, "profile");
            var previous = ServerOptions.get();
            for (String invalid : List.of("sleep.detach=true", "leaves.distance=1", "leaves.batch=0", "leaves.batch=4097", "items.minimum=0", "mob.range=0", "mob.inactive=21", "mob.repath=19", "drops.wetMerge=9", "sleep.brewing=1", "leaves.perTick=0", "network.mib=17", "candidates.minimum=0", "recipes.single=2", "preset=x", "priority=", "mob.confined=21", "hopper.interval=0",
                    "hopper.idle=99", "hopper.amount=-1", "feature.noise=yes", "x=z", "bad", "crop.speed=?")) {
                try {
                    ServerOptions.apply(List.of("feature.candidates=false", invalid));
                    throw new AssertionError(invalid);
                } catch (IllegalArgumentException expected) {
                    require(previous == ServerOptions.get() && FeatureTrial.CANDIDATES.active() == null, "partial reload");
                }
            }
            try {
                ServerOptions.apply(List.of("priority=cpu", "priority=memory"));
                throw new AssertionError("duplicate");
            } catch (IllegalArgumentException expected) {
                require(previous == ServerOptions.get(), "duplicate reload");
            }
            require(ServerOptions.parse(List.of("priority=memory")).mixedLimit() == 0, "memory");
            transfer(level, p);
            growth(level, p.above(5));
            livestock(level, p.above(9));
            DispatchTest.check(test, p.above(32));
        } finally {
            ServerOptions.apply(List.of());
        }
    }

    public static int count(Container container) {
        int sum = 0;
        for (int i = 0; i < container.getContainerSize(); i++) {
            var stack = container.getItem(i);
            require(stack.getCount() <= stack.getMaxStackSize(), "overflow");
            sum += stack.getCount();
        }
        return sum;
    }

    public static BlockState setup(ServerLevel level, BlockPos p) {
        level.setBlockAndUpdate(p.below(), Blocks.BARREL.defaultBlockState());
        level.setBlockAndUpdate(p.above(), Blocks.BARREL.defaultBlockState());
        var state = Blocks.HOPPER.defaultBlockState().setValue(HopperBlock.FACING, Direction.DOWN);
        level.setBlockAndUpdate(p, state);
        return state;
    }

    private static void transfer(ServerLevel level, BlockPos p) {
        var state = setup(level, p);
        var hopper = (HopperBlockEntity) level.getBlockEntity(p);
        var dst = (Container) level.getBlockEntity(p.below());
        var src = (Container) level.getBlockEntity(p.above());
        for (int amount : new int[]{1, 2, 4, 16, 64}) {
            ServerOptions.apply(List.of("hopper.amount=" + amount));
            for (int stock : new int[]{1, 2, 3, 4, 5, 64}) {
                for (int free = 0; free <= 5; free++) {
                    for (int kind = 0; kind < 4; kind++) {
                        hopper.clearContent();
                        dst.clearContent();
                        for (int t = 0; t < 9; t++) HopperBlockEntity.pushItemsTick(level, p, state, hopper);
                        for (int i = 0; i < dst.getContainerSize(); i++) dst.setItem(i, new ItemStack(Items.STONE, 64));
                        dst.setItem(0, new ItemStack(kind == 2 ? Items.DIRT : Items.STONE, 64 - free));
                        if (kind == 1) {
                            dst.setItem(0, new ItemStack(Items.STONE, 64 - (free + 1) / 2));
                            dst.setItem(1, new ItemStack(Items.STONE, 64 - free / 2));
                        }
                        if (kind == 3) dst.setItem(0, ItemStack.EMPTY);
                        int capacity = kind == 2 ? 0 : kind == 3 ? 64 : free;
                        int expected = Math.min(Math.min(stock, amount), capacity);
                        int before = count(dst);
                        hopper.setItem(2, new ItemStack(Items.STONE, stock));
                        HopperBlockEntity.pushItemsTick(level, p, state, hopper);
                        require(count(dst) - before == expected && count(hopper) == stock - expected
                                && count(src) == 0, "barrel " + amount + "/" + stock + "/" + free + "/" + kind);
                        if (kind == 2) require(dst.getItem(0).is(Items.DIRT), "wrong type");
                    }
                }
            }
        }
        hopper.clearContent();
        dst.clearContent();
        // Drain the previous cooldown before checking a fresh polling cycle.
        ServerOptions.apply(List.of("hopper.interval=16", "hopper.amount=2"));
        for (int t = 0; t < 9; t++) HopperBlockEntity.pushItemsTick(level, p, state, hopper);
        hopper.setItem(0, new ItemStack(Items.STONE, 5));
        var locked = state.setValue(HopperBlock.ENABLED, false);
        HopperBlockEntity.pushItemsTick(level, p, locked, hopper);
        require(count(dst) == 0 && count(hopper) == 5, "powered hopper");
        for (int t = 0; t < 16; t++) {
            HopperBlockEntity.pushItemsTick(level, p, state, hopper);
            require(count(dst) == 2 && count(hopper) == 3, "transfer interval");
        }
        HopperBlockEntity.pushItemsTick(level, p, state, hopper);
        require(count(dst) == 4 && count(hopper) == 1, "second batch");
        hopper.clearContent();
        dst.clearContent();
        for (int t = 0; t < 17; t++) HopperBlockEntity.pushItemsTick(level, p, state, hopper);
        ServerOptions.apply(List.of("hopper.idle=4"));
        HopperBlockEntity.pushItemsTick(level, p, state, hopper);
        src.setItem(0, new ItemStack(Items.STONE, 4));
        for (int t = 0; t < 3; t++) {
            HopperBlockEntity.pushItemsTick(level, p, state, hopper);
            require(count(src) == 4 && count(hopper) == 0, "idle poll too early");
        }
        HopperBlockEntity.pushItemsTick(level, p, state, hopper);
        require(count(hopper) == 1 && count(src) == 3, "idle wake");
        src.clearContent();
        hopper.clearContent();
        dst.clearContent();
        for (int i = -1; i <= 1; i++) level.setBlockAndUpdate(p.above(i), Blocks.AIR.defaultBlockState());
    }

    public abstract static class Wheat extends CropBlock {
        private Wheat(Properties settings) { super(settings); }

        public static float speed(ServerLevel level, BlockPos pos) {
            return getGrowthSpeed(Blocks.WHEAT, level, pos);
        }
    }

    private static void growth(ServerLevel level, BlockPos pos) {
        for (int mask = 0; mask < 256; mask++) {
            int bit = 0;
            for (int i = -1; i <= 1; i++) {
                for (int j = -1; j <= 1; j++) {
                    var p = pos.offset(i, 0, j);
                    var soil = Blocks.FARMLAND.defaultBlockState().setValue(FarmlandBlock.MOISTURE,
                            ((mask + i + j) & 1) == 0 ? 0 : 7);
                    level.setBlock(p.below(), soil, 2);
                    boolean planted = (i == 0 && j == 0) || (mask & (1 << bit++)) != 0;
                    level.setBlock(p, (planted ? Blocks.WHEAT : Blocks.AIR).defaultBlockState(), 2);
                }
            }
            ServerOptions.apply(List.of());
            float expected = Wheat.speed(level, pos);
            ServerOptions.apply(List.of("crop.speed=true"));
            require(Wheat.speed(level, pos) == expected, "crop " + mask);
        }
        for (var p : BlockPos.betweenClosed(pos.offset(-1, -1, -1), pos.offset(1, 0, 1))) {
            level.setBlock(p, Blocks.AIR.defaultBlockState(), 2);
        }
    }

    private static void livestock(ServerLevel level, BlockPos pos) {
        var pig = EntityTypes.PIG.create(level, EntitySpawnReason.COMMAND);
        var boat = EntityTypes.OAK_BOAT.create(level, EntitySpawnReason.COMMAND);
        pig.snapTo(pos.getX() + .5, pos.getY(), pos.getZ() + .5, 0, 0);
        boat.snapTo(pig.getX(), pig.getY(), pig.getZ(), 0, 0);
        require(pig.startRiding(boat), "board");
        require(!Livestock.pause(pig), "unexpected pause");
        ServerOptions.apply(List.of("mob.passenger=4", "mob.confined=4"));
        int skipped = 0;
        for (int t = 0; t < 8; t++) {
            pig.tickCount = t;
            if (Livestock.pause(pig)) skipped++;
        }
        require(skipped == 6, "passenger cadence");
        pig.stopRiding();
        pig.snapTo(pos.getX() + .5, pos.getY(), pos.getZ() + .5, 0, 0);
        pig.setOnGround(true);
        pig.tickCount = 1 - (pig.getId() & 3) + 4;
        require(!Livestock.pause(pig), "open air");
        for (Direction d : Direction.Plane.HORIZONTAL) {
            for (int i = 0; i < 2; i++) level.setBlockAndUpdate(pos.relative(d).above(i), Blocks.STONE.defaultBlockState());
        }
        require(Livestock.pause(pig), "enclosed");
        pig.hurtTime = 1;
        require(!Livestock.pause(pig), "hurt");
        pig.hurtTime = 0;
        for (Direction d : Direction.Plane.HORIZONTAL) {
            for (int i = 0; i < 2; i++) level.setBlockAndUpdate(pos.relative(d).above(i), Blocks.AIR.defaultBlockState());
        }
        require(!Livestock.pause(pig), "escape");
        pig.discard();
        boat.discard();
    }
}
