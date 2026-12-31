package com.oz_coden.dust.fabric;

import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.Container;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.HopperBlock;
import net.minecraft.world.level.block.entity.HopperBlockEntity;

public final class TransportTest {
    private TransportTest() {}

    private static void check(boolean pass, String label) {
        if (!pass) throw new AssertionError(label);
    }

    private static int count(Container c) {
        int n = 0;
        for (int i = 0; i < c.getContainerSize(); i++) {
            var stack = c.getItem(i);
            check(stack.getCount() <= stack.getMaxStackSize(), "overflow");
            n += stack.getCount();
        }
        return n;
    }

    static BlockPos step(BlockPos p, int i) {
        int row = i / 12;
        int offset = i % 12;
        return p.offset(row % 2 == 0 ? offset : 11 - offset, 0, row);
    }

    static Direction facing(int i) {
        if (i % 12 == 11) return Direction.SOUTH;
        return i / 12 % 2 == 0 ? Direction.EAST : Direction.WEST;
    }

    private static void longLine(ServerLevel level, BlockPos start) {
        var p = new BlockPos((start.getX() & ~15) + 1, start.getY(), (start.getZ() & ~15) + 1);
        var end = step(p, 100);
        for (int i = 0; i < 100; i++) {
            level.setBlock(step(p, i), Blocks.HOPPER.defaultBlockState().setValue(HopperBlock.FACING, facing(i)), 2);
        }
        level.setBlock(end, Blocks.BARREL.defaultBlockState(), 2);
        var src = (HopperBlockEntity) level.getBlockEntity(p);
        var first = (HopperBlockEntity) level.getBlockEntity(step(p, 1));
        var dst = (Container) level.getBlockEntity(end);
        for (int limit : new int[]{15, 98, 99, 127}) {
            ServerOptions.apply(List.of("preset=bulk", "hopper.interval=1", "hopper.routeLimit=" + limit,
                    "hopper.routeCache=" + (limit == 99)));
            src.setItem(0, new ItemStack(Items.STONE, 64));
            HopperBlockEntity.pushItemsTick(level, p, src.getBlockState(), src);
            check(src.isEmpty() && count(dst) == (limit >= 99 ? 64 : 0) && count(dst) + count(first) == 64,
                    "line boundary " + limit);
            dst.clearContent();
            first.clearContent();
        }
        ServerOptions.apply(List.of("preset=bulk", "hopper.interval=1", "hopper.virtual=true"));
        var middle = step(p, 72);
        var state = level.getBlockState(middle);
        for (int i = 0; i < 3; i++) {
            src.setItem(0, new ItemStack(Items.STONE, 64));
            HopperBlockEntity.pushItemsTick(level, p, src.getBlockState(), src);
            check(src.isEmpty() && count(dst) == 64 && first.isEmpty() && HopperRoute.reused() == i,
                    "virtual forwarding " + i);
            dst.clearContent();
        }
        level.setBlock(middle, state.setValue(HopperBlock.ENABLED, false), 2);
        src.setItem(0, new ItemStack(Items.STONE, 64));
        HopperBlockEntity.pushItemsTick(level, p, src.getBlockState(), src);
        check(count(first) == 64 && dst.isEmpty() && HopperRoute.reused() == 2, "locked middle");
        first.clearContent();
        level.setBlock(middle, state, 2);
        src.setItem(0, new ItemStack(Items.STONE, 64));
        HopperBlockEntity.pushItemsTick(level, p, src.getBlockState(), src);
        check(count(dst) == 64, "virtual reconnect");
        dst.clearContent();
        level.setBlock(middle, Blocks.AIR.defaultBlockState(), 2);
        src.setItem(0, new ItemStack(Items.STONE, 64));
        HopperBlockEntity.pushItemsTick(level, p, src.getBlockState(), src);
        check(count(first) == 64 && dst.isEmpty(), "broken virtual link");
        first.clearContent();
        level.setBlock(middle, state, 2);
        src.setItem(0, new ItemStack(Items.STONE, 64));
        HopperBlockEntity.pushItemsTick(level, p, src.getBlockState(), src);
        check(count(dst) == 64, "replacement relay");
        dst.clearContent();
        // A moving line must wake for a new side input even with its lease continually renewed.
        var side = (HopperBlockEntity) level.getBlockEntity(step(p, 72));
        for (var block : List.of(Blocks.BARREL, Blocks.CHEST, Blocks.TRAPPED_CHEST, Blocks.SHULKER_BOX)) {
            var above = side.getBlockPos().above();
            level.setBlock(above, block.defaultBlockState(), 2);
            var extra = (Container) level.getBlockEntity(above);
            for (int tick = 0; tick < 4; tick++) {
                HopperBlockEntity.pushItemsTick(level, side.getBlockPos(), side.getBlockState(), side);
            }
            extra.setItem(0, new ItemStack(Items.DIRT, 7));
            HopperBlockEntity.pushItemsTick(level, side.getBlockPos(), side.getBlockState(), side);
            int taken = block == Blocks.BARREL || block == Blocks.CHEST ? 7 : 1;
            check(count(side) == taken && count(extra) == 7 - taken, "wake " + block);
            extra.clearContent();
            src.setItem(0, new ItemStack(Items.STONE, 64));
            HopperBlockEntity.pushItemsTick(level, p, src.getBlockState(), src);
            check(count(first) == 64 && dst.isEmpty() && count(side) == taken, "occupied relay");
            side.clearContent();
            first.clearContent();
            level.setBlock(above, Blocks.AIR.defaultBlockState(), 2);
        }
        // Continuously refreshing the relay window must still permit ordinary intake.
        ServerOptions.apply(List.of("preset=bulk", "hopper.interval=1", "hopper.relayIdle=8",
                "hopper.storageSleep=false", "hopper.wake=false"));
        var top = side.getBlockPos().above();
        level.setBlock(top, Blocks.BARREL.defaultBlockState(), 2);
        var extra = (Container) level.getBlockEntity(top);
        for (int t = 0; t <= 8; t++) {
            if (t == 1) extra.setItem(0, new ItemStack(Items.APPLE));
            src.setItem(0, new ItemStack(Items.STONE));
            HopperBlockEntity.pushItemsTick(level, p, src.getBlockState(), src);
            HopperBlockEntity.pushItemsTick(level, side.getBlockPos(), side.getBlockState(), side);
            check(count(dst) == t + 1 && count(side) == (t == 8 ? 1 : 0), "relay cadence " + t);
        }
        check(extra.isEmpty(), "starvation");
        side.clearContent();
        dst.clearContent();
        level.setBlock(top, Blocks.AIR.defaultBlockState(), 2);
        for (int i = 0; i <= 100; i++) level.setBlock(step(p, i), Blocks.AIR.defaultBlockState(), 2);
        ServerOptions.apply(List.of());
    }

    private static void boundary(ServerLevel level, BlockPos origin) {
        var p = new BlockPos((origin.getX() & ~15) + 14, origin.getY(), origin.getZ());
        var q = p.east();
        var r = q.east();
        var east = Blocks.HOPPER.defaultBlockState().setValue(HopperBlock.FACING, Direction.EAST);
        level.setBlock(p, east, 2);
        level.setBlock(q, east, 2);
        level.setBlock(r, Blocks.BARREL.defaultBlockState(), 2);
        var src = (HopperBlockEntity) level.getBlockEntity(p);
        var relay = (HopperBlockEntity) level.getBlockEntity(q);
        var dst = (Container) level.getBlockEntity(r);
        for (boolean cross : List.of(false, true)) {
            ServerOptions.apply(List.of("preset=bulk", "hopper.interval=1", "hopper.virtual=true", "hopper.crossChunks=" + cross));
            src.setItem(0, new ItemStack(Items.STONE, 11));
            HopperBlockEntity.pushItemsTick(level, p, east, src);
            int expected = cross && level.isPositionEntityTicking(r) ? 11 : 0;
            check(count(dst) == expected && count(relay) == 11 - expected && src.isEmpty(), "chunk guard");
            relay.clearContent();
            dst.clearContent();
        }
        for (var pos : List.of(p, q, r)) level.setBlock(pos, Blocks.AIR.defaultBlockState(), 2);
        ServerOptions.apply(List.of());
    }

    static void check(ServerLevel l, BlockPos origin) {
        longLine(l, origin);
        boundary(l, origin);
        var p = new BlockPos((origin.getX() & ~15) + 4, origin.getY(), (origin.getZ() & ~15) + 4);
        var east = Blocks.HOPPER.defaultBlockState().setValue(HopperBlock.FACING, Direction.EAST);
        var south = east.setValue(HopperBlock.FACING, Direction.SOUTH);
        var q = p.east();
        var r = q.south();
        var end = r.south();
        for (boolean cache : List.of(false, true)) {
            ServerOptions.apply(List.of("hopper.linkAmount=16", "hopper.amount=16", "hopper.chestAmount=8",
                    "hopper.route=true", "hopper.routeCache=" + cache, "hopper.intake=16", "hopper.interval=1"));
            l.setBlock(p, east, 2);
            l.setBlock(q, south, 2);
            l.setBlock(r, south, 2);
            l.setBlock(p.above(), Blocks.BARREL.defaultBlockState(), 2);
            l.setBlock(end, Blocks.BARREL.defaultBlockState(), 2);
            var src = (Container) l.getBlockEntity(p.above());
            var a = (HopperBlockEntity) l.getBlockEntity(p);
            var b = (HopperBlockEntity) l.getBlockEntity(q);
            var c = (HopperBlockEntity) l.getBlockEntity(r);
            var dst = (Container) l.getBlockEntity(end);
            src.setItem(0, new ItemStack(Items.STONE, 64));
            for (int i = 0; i < 5; i++) HopperBlockEntity.pushItemsTick(l, p, east, a);
            check(a.isEmpty() && b.isEmpty() && c.isEmpty() && src.isEmpty() && count(dst) == 64, "bypass");
            for (int i = 0; i < dst.getContainerSize(); i++) dst.setItem(i, new ItemStack(Items.STONE, 64));
            for (int n : new int[]{3, 16, 64}) {
                for (int free = 0; free < 17; free++) {
                    dst.setItem(0, new ItemStack(Items.STONE, 64 - free));
                    a.setItem(0, new ItemStack(Items.STONE, n));
                    HopperBlockEntity.pushItemsTick(l, p, east, a);
                    int moved = Math.min(n, free);
                    check(dst.getItem(0).getCount() == 64 - free + moved && count(a) + count(b) + moved == n
                            && count(b) == (free == 0 ? Math.min(16, n) : 0), "partial or blocked");
                    a.clearContent();
                    b.clearContent();
                }
            }
            dst.clearContent();
            for (int i = 0; i < 4; i++) {
                if (i == 0) l.setBlock(r, south.setValue(HopperBlock.ENABLED, false), 2);
                if (i == 1) {
                    l.setBlock(r, south, 2);
                    c.setItem(0, new ItemStack(Items.DIRT));
                }
                if (i == 2) {
                    c.clearContent();
                    l.setBlock(r, south.setValue(HopperBlock.FACING, Direction.NORTH), 2);
                }
                if (i == 3) l.setBlock(r, Blocks.AIR.defaultBlockState(), 2);
                a.setItem(0, new ItemStack(Items.STONE, 17));
                HopperBlockEntity.pushItemsTick(l, p, east, a);
                check(count(a) == 1 && count(b) == 16 && dst.isEmpty(), "route changed " + i);
                b.clearContent();
                a.clearContent();
            }
            l.setBlock(r, south, 2);
            l.setBlock(end, Blocks.CHEST.defaultBlockState(), 2);
            dst = (Container) l.getBlockEntity(end);
            a.setItem(0, new ItemStack(Items.STONE, 17));
            HopperBlockEntity.pushItemsTick(l, p, east, a);
            check(count(a) == 9 && count(dst) == 8 && b.isEmpty(), "replacement");
            dst.clearContent();
            a.clearContent();
            for (int i = 0; i < 5; i++) a.setItem(i, new ItemStack(Items.STONE, i == 4 ? 62 : 64));
            src.setItem(0, new ItemStack(Items.STONE, 16));
            check(HopperBlockEntity.suckInItems(l, a) && count(a) == 320 && count(src) == 14, "partial intake");
            src.clearContent();
            a.clearContent();
            ServerOptions.apply(List.of("hopper.linkAmount=64", "hopper.interval=1"));
            a.setItem(0, new ItemStack(Items.STONE, 64));
            HopperBlockEntity.pushItemsTick(l, p, east, a);
            check(a.isEmpty() && count(b) == 64 && dst.isEmpty(), "physical");
            HopperBlockEntity.pushItemsTick(l, q, south, b);
            c = (HopperBlockEntity) l.getBlockEntity(r);
            check(b.isEmpty() && count(c) == 64, "receiver delay");
            c.clearContent();
            for (var at : List.of(end, r, q, p, p.above())) l.setBlock(at, Blocks.AIR.defaultBlockState(), 2);
        }
        ServerOptions.apply(List.of());
    }
}
