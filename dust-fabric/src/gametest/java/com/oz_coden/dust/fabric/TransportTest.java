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

    static void check(ServerLevel l, BlockPos origin) {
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
