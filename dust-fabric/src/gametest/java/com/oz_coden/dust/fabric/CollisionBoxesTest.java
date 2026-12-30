package com.oz_coden.dust.fabric;

import java.util.ArrayList;
import java.util.List;
import java.util.Random;
import java.util.function.Function;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

final class CollisionBoxesTest {
    private CollisionBoxesTest() {}

    private static void compare(AABB box, Vec3 delta, List<AABB> targets) {
        boolean reference = box.collidedAlongVector(delta, targets);
        if (CollisionBoxes.intersects(box, delta, targets) != reference
                || (CollisionBoxes.reusable(box, delta) && !box.equals(box.move(delta.x, delta.y, delta.z)))) {
            throw new AssertionError(box + " " + delta + " " + targets);
        }
    }

    static void cases(int count) {
        var random = new Random(21);
        for (int n = 0; n < count; n++) {
            double x = n % 3 == 0 ? 29_999_980 : n % 3 == 1 ? -29_999_980 : -.5;
            double size = n % 4 == 0 ? 0 : random.nextDouble() * 2;
            var box = new AABB(x, 1, -1, x + size, 1 + size, 0);
            double low = x + size + (n % 2 == 0 ? 1.0e-7 : random.nextDouble() - .5);
            var other = new AABB(low, 1, -1, low + .25, 2, 0);
            var delta = new Vec3(random.nextDouble() * 5 - 2, random.nextDouble() - .5, 0);
            compare(box, delta, List.of(other));
            compare(box, Vec3.ZERO, new ArrayList<>(List.of(other)));
        }
        var unit = new AABB(0, 0, 0, 1, 1, 1);
        var beyond = unit.move(2, 0, 0);
        compare(unit, new Vec3(4, 0, 0), List.of(beyond));
        compare(unit, Vec3.ZERO, List.of(unit, beyond));
        compare(unit, Vec3.ZERO, List.of());
        compare(unit, Vec3.ZERO, java.util.Collections.singletonList(unit));
        compare(new AABB(-0.0, 0, 0, 1, 1, 1), Vec3.ZERO, List.of(unit));
        compare(unit, Vec3.ZERO, new java.util.AbstractList<>() {
            @Override public int size() { return 1; }
            @Override public AABB get(int index) { return unit; }
            @Override public AABB getFirst() { throw new AssertionError("Unexpected shortcut"); }
        });
    }

    static void check(GameTestHelper test, Function<String, String> command) {
        var level = test.getLevel();
        var pos = test.absolutePos(new net.minecraft.core.BlockPos(1, 1, 1));
        var previous = level.getBlockState(pos);
        var item = new ItemEntity(level, pos.getX() + .5, pos.getY() + 1, pos.getZ() + .5,
                new ItemStack(Items.STONE), 0, 0, 0);
        try {
            level.setBlockAndUpdate(pos, Blocks.STONE.defaultBlockState());
            for (var mode : List.of("verify", "on", "off")) {
                command.apply("collisions " + mode);
                cases(1024);
                var stats = command.apply("collisions");
                test.assertTrue(stats.startsWith("Dust | collisions " + mode + " | ")
                        && stats.endsWith("mismatches=0"), stats);
                command.apply("reset");
                test.assertTrue(command.apply("collisions").endsWith(mode
                        + " | checks=0 shifts=0 fallback=0 mismatches=0"), "Collision reset");
                var down = new Vec3(0, -.1, 0);
                var actual = Entity.collideBoundingBox(item, down, item.getBoundingBox(), level, List.of());
                test.assertTrue(actual.equals(Vec3.ZERO), "Collision with floor " + actual);
                var start = item.position();
                test.assertTrue(item.collidedWithShapeMovingFrom(start, start, List.of(item.getBoundingBox())),
                        "Overlapping box missed");
                if (mode.equals("verify")) {
                    String report = command.apply("collisions");
                    test.assertTrue(report.endsWith("checks=2 shifts=1 fallback=0 mismatches=0"), report);
                }
            }
        } finally {
            command.apply("collisions off");
            item.discard();
            level.setBlockAndUpdate(pos, previous);
        }
    }
}
