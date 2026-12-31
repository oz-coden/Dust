package com.oz_coden.dust.fabric;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Predicate;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.ExperienceOrb;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.Vec3;

final class DensityTest {
    private DensityTest() {}

    static List<ItemEntity> find(ServerLevel level, ItemEntity item, double radius) {
        var box = item.getBoundingBox().inflate(radius, 0, radius);
        Predicate<ItemEntity> match = x -> x != item && x.getItem().getItem() == item.getItem().getItem();
        return DropIndex.query(item, level, ItemEntity.class, box, match,
                args -> level.getEntitiesOfClass(ItemEntity.class, box, match));
    }

    private static void piles(ServerLevel level, BlockPos p) {
        for (int count : new int[]{1, 16, 32, 33}) {
            var items = new ArrayList<ItemEntity>();
            ServerOptions.apply(List.of("drops.autoIndex=true", "drops.pile=true", "drops.fit=true"));
            try {
                for (int n = 0; n < 128; n++) {
                    var item = new ItemEntity(level, p.getX() + 0.5, p.getY(), p.getZ() + 0.5,
                            new ItemStack(Items.STONE, count), 0, 0, 0);
                    item.setNoGravity(true);
                    item.tickCount = 39;
                    if (!level.addFreshEntity(item)) throw new AssertionError("insert pile");
                    items.add(item);
                }
                var first = items.getFirst();
                var rest = items.subList(1, items.size());
                var last = items.getLast();
                last.setTarget(new java.util.UUID(1, 2));
                if (DropPile.compact(first, rest)) throw new AssertionError("pickup target");
                last.setTarget(null);
                last.setPos(last.getX() + 0.1, last.getY(), last.getZ());
                if (DropPile.compact(first, rest)) throw new AssertionError("offset");
                last.setPos(first.position());
                last.setItem(new ItemStack(Items.DIRT, count));
                if (DropPile.compact(first, rest)) throw new AssertionError("kind");
                last.setItem(new ItemStack(Items.STONE, count));
                level.tickNonPassenger(first);
                int alive = 0, total = 0;
                for (var item : items) {
                    if (!item.isRemoved()) {
                        alive++;
                        if (!item.getItem().is(Items.STONE) || item.getItem().getCount() > 64) {
                            throw new AssertionError("stack limit");
                        }
                        total += item.getItem().getCount();
                    }
                }
                int expected = count > 32 ? 128 : 128 * count / 64;
                if (alive != expected || total != 128 * count || DropPile.merged() != 128 - expected) {
                    throw new AssertionError("pile " + count + "/" + alive + "/" + total);
                }
            } finally {
                for (var item : items) item.discard();
                ServerOptions.apply(List.of());
            }
        }
    }

    static void check(ServerLevel level, BlockPos start) {
        var p = new BlockPos((start.getX() & ~15) + 1, start.getY(), (start.getZ() & ~15) + 1);
        var drops = new ArrayList<ItemEntity>();
        try {
            for (int i = 0; i < 96; i++) {
                var item = new ItemEntity(level, p.getX() + i % 12, p.getY(), p.getZ() + i / 12,
                        new ItemStack(i % 2 == 0 ? Items.STONE : Items.DIRT), 0, 0, 0);
                drops.add(item);
                if (!level.addFreshEntity(item)) throw new AssertionError("spawn");
            }
            for (int mode = 1; mode <= 4; mode++) {
                ServerOptions.apply(List.of("drops.index=" + (mode != 2), "drops.grid=" + (mode != 1),
                        "drops.autoIndex=" + (mode == 4)));
                var moved = drops.get(95);
                for (int step = 0; step < 4; step++) {
                    if (step == 1) moved.setPos(p.getX() + 0.1, p.getY(), p.getZ() + 0.2);
                    if (step == 2) moved.setItem(new ItemStack(Items.STONE));
                    if (step == 3) drops.get(86 + mode).discard();
                    for (var item : drops) {
                        if (item.isRemoved()) continue;
                        double radius = step % 2 == 0 ? 0.5 : 3;
                        var expected = level.getEntitiesOfClass(ItemEntity.class,
                                item.getBoundingBox().inflate(radius, 0, radius),
                                x -> x != item && x.getItem().getItem() == item.getItem().getItem());
                        if (!expected.equals(find(level, item, radius))) throw new AssertionError("order " + step);
                    }
                }
                if (DropIndex.queries() == 0 || DropIndex.selected() >= DropIndex.examined()) {
                    throw new AssertionError("index inactive");
                }
                moved.setPos(p.getX() + 11, p.getY(), p.getZ() + 7);
                moved.setItem(new ItemStack(Items.DIRT));
            }
            ServerOptions.apply(List.of("drops.index=true", "drops.grid=true"));
            drops.getFirst().tickCount = 39;
            long before = DropIndex.queries();
            level.tickNonPassenger(drops.getFirst());
            if (DropIndex.queries() <= before) throw new AssertionError("merge path inactive");
        } finally {
            for (var item : drops) item.discard();
            ServerOptions.apply(List.of());
        }

        piles(level, p);
        ServerOptions.apply(List.of("xp.ground=true"));
        level.setBlock(p.below(), Blocks.STONE.defaultBlockState(), 2);
        var orb = new ExperienceOrb(level, Vec3.atBottomCenterOf(p), Vec3.ZERO, 3);
        try {
            if (!level.addFreshEntity(orb)) throw new AssertionError("orb");
            orb.setDeltaMovement(Vec3.ZERO);
            for (int i = 0; i < 32; i++) level.tickNonPassenger(orb);
            if (OrbRest.grounded() < 15 || orb.tickCount != 32 || orb.getY() != p.getY()) {
                throw new AssertionError("ground " + OrbRest.grounded() + " " + orb.getDeltaMovement());
            }
            level.setBlock(p.below(), Blocks.AIR.defaultBlockState(), 2);
            level.tickNonPassenger(orb);
            if (orb.getY() >= p.getY() || orb.getValue() != 3) throw new AssertionError("floor removed");
        } finally {
            orb.discard();
            level.setBlock(p.below(), Blocks.AIR.defaultBlockState(), 2);
            ServerOptions.apply(List.of());
        }
    }
}
