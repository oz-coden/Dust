package com.oz_coden.dust.fabric;

import java.util.ArrayList;
import java.util.List;
import java.util.Random;
import java.util.function.Function;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

final class BlockContactsTest {
    private record Visit(BlockPos position, int step) {}

    private static void compare(Vec3 from, Vec3 to, AABB box, int limit) {
        var expected = new ArrayList<Visit>();
        var actual = new ArrayList<Visit>();
        boolean reference = BlockGetter.forEachBlockIntersectedBetween(from, to, box, (p, step) -> {
            expected.add(new Visit(p.immutable(), step));
            return expected.size() != limit;
        });
        boolean result = BlockContacts.visit(from, to, box, (p, step) -> {
            actual.add(new Visit(p.immutable(), step));
            return actual.size() != limit;
        });
        if (result != reference || !actual.equals(expected)) {
            throw new AssertionError(from + " -> " + to + " " + box + " " + expected + " != " + actual);
        }
    }

    static void cases(int count) {
        var random = new Random(20);
        for (int i = 0; i < count; i++) {
            double x = switch (i % 5) {
                case 0 -> -29_999_980;
                case 1 -> 29_999_980;
                case 2 -> -1;
                default -> random.nextDouble() * 50 - 25;
            };
            double y = random.nextDouble() * 10 - 5;
            double z = random.nextDouble() * 2 - 1;
            double span = i % 16 == 0 ? 4.5 : random.nextDouble() * 1.6;
            var box = new AABB(x, y, z, x + span, y + 2 * span, z + span);
            var to = new Vec3(x, y, z);
            var from = switch (i % 8) {
                case 0 -> to;
                case 1 -> to.add(1.0e-5F, 0, 0);
                case 2 -> to.add(0, -0.000009, 0);
                case 3 -> to.add(1.2, -0.5, 0);
                default -> to.add(random.nextDouble() * .2 - .1, random.nextDouble() * .2 - .1,
                        random.nextDouble() * .2 - .1);
            };
            compare(from, to, box, 0);
            compare(from, to, box, 1 + random.nextInt(5));
        }
        var box = new AABB(-1, 0, 0, 1, 2, 1);
        for (int n = 0; n <= 18; n++) compare(Vec3.ZERO, Vec3.ZERO, box, n);
        for (double x : List.of(-1.0, -1e-8, 0.0, 1e-8, 1.0)) {
            compare(Vec3.ZERO, new Vec3(x, 0, 0), box, 0);
        }
    }

    static void crossings(int count) {
        var random = new Random(21);
        for (int i = 0; i < count; i++) {
            double edge = i % 7 == 0 ? 29_999_979 : i % 7 == 1 ? -29_999_979 : random.nextInt(512) - 256;
            double width = .01 + random.nextDouble() * .94;
            double lo = edge + switch (i % 11) {
                case 0 -> 1.0e-5;
                case 1 -> 1 - width - 1.0e-5;
                default -> (.001 + random.nextDouble() * .998) * (1 - width);
            };
            var box = new AABB(lo, lo, lo, lo + width, lo + width, lo + width);
            var to = new Vec3(lo, lo, lo);
            double d = (i % 2 == 0 ? -1 : 1) * (i % 5 < 2 ? 1 : .6 + .4 * random.nextDouble());
            var from = switch (i % 3) {
                case 0 -> to.add(d, 0, 0);
                case 1 -> to.add(0, d, 0);
                default -> to.add(0, 0, d);
            };
            for (int limit = 0; limit <= 2; limit++) compare(from, to, box, limit);
        }
    }

    static void check(GameTestHelper test, Function<String, String> command) {
        try {
            for (String mode : List.of("verify", "on")) {
                command.apply("contacts " + mode);
                cases(1024);
                crossings(512);
                String report = command.apply("contacts");
                test.assertTrue(report.matches(".*contacts " + mode
                        + " .+scans=[1-9][0-9]* still=[1-9][0-9]* fallback=[1-9][0-9]* mismatches=0"), report);
                command.apply("reset");
                test.assertTrue(command.apply("contacts").endsWith(mode
                        + " | scans=0 still=0 fallback=0 mismatches=0"), "Contact reset");

                var pos = test.absolutePos(new BlockPos(1, 2, 1));
                var item = new ItemEntity(test.getLevel(), pos.getX() + .5, pos.getY(), pos.getZ() + .5,
                        new ItemStack(Items.STONE), 0, 0, 0);
                item.setNoGravity(true);
                for (int i = 0; i < 8; i++) item.tick();
                test.assertTrue(item.getAge() == 8 && item.getItem().getCount() == 1, "Dropped item changed");
                item.discard();
                String observed = command.apply("contacts");
                test.assertTrue(observed.matches(".*contacts " + mode
                        + " .+scans=[1-9][0-9]* still=[1-9][0-9]* fallback=0 mismatches=0"), observed);
            }
        } finally {
            command.apply("contacts off");
        }
    }
}
