package com.oz_coden.dust.fabric;

import java.lang.management.ManagementFactory;
import java.util.Set;
import java.util.function.Function;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.level.PathNavigationRegion;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.pathfinder.Path;
import net.minecraft.world.level.pathfinder.PathFinder;
import net.minecraft.world.level.pathfinder.PathType;
import net.minecraft.world.level.pathfinder.PathfindingContext;
import net.minecraft.world.level.pathfinder.WalkNodeEvaluator;

final class WalkTest {
    private WalkTest() {}

    static void check(GameTestHelper test, Function<String, String> command) {
        var level = test.getLevel();
        var origin = test.absolutePos(BlockPos.ZERO).above(28);
        var stone = Blocks.STONE.defaultBlockState();
        for (int x = -2; x <= 50; x++) {
            for (int z = -4; z <= 4; z++) level.setBlock(origin.offset(x, -1, z), stone, 2);
        }
        var region = new PathNavigationRegion(level, origin.offset(-8, -8, -12), origin.offset(58, 8, 12));
        var pig = EntityTypes.PIG.create(level, EntitySpawnReason.COMMAND);
        var cow = EntityTypes.COW.create(level, EntitySpawnReason.COMMAND);
        var golem = EntityTypes.IRON_GOLEM.create(level, EntitySpawnReason.COMMAND);
        for (Mob mob : new Mob[]{pig, cow, golem}) {
            mob.snapTo(origin.getX() + 0.5, origin.getY(), origin.getZ() + 0.5, 0, 0);
            mob.setOnGround(true);
        }
        var target = Set.of(origin.offset(40, 0, 0));
        var finder = new PathFinder(new WalkNodeEvaluator(), 2048);
        command.apply("paths off");
        command.apply("walk verify");
        finder.findPath(region, golem, target, 110, 0, 1);
        new PathFinder(new WalkNodeEvaluator() {}, 2048).findPath(region, cow, target, 110, 0, 1);
        test.assertTrue(command.apply("walk").endsWith("verify | columns=0 cells=0 fallback=0 mismatches=0"),
                "Wide mobs and nonstandard evaluators must bypass the shortcut");

        for (String layout : new String[]{"open", "detour", "blocked"}) {
            for (int x = 7; x < 40; x += 16) {
                int gap = x % 32 == 7 ? 3 : -3;
                for (int z = -4; z <= 4; z++) {
                    boolean wall = layout.equals("blocked") || (layout.equals("detour") && Math.abs(z - gap) > 1);
                    for (int h = 0; h < 4; h++) {
                        var pos = origin.offset(x, h, z);
                        level.setBlock(pos, wall ? stone : Blocks.AIR.defaultBlockState(), 2);
                        // The test edits all three layouts synchronously, including outside the ticking area.
                        level.getPathTypeCache().invalidate(pos);
                    }
                }
            }
            for (Mob mob : new Mob[]{pig, cow}) {
                for (var goals : Set.of(target, Set.of(origin.offset(18, 0, -1), origin.offset(32, 0, 1)))) {
                    command.apply("walk off");
                    var reference = finder.findPath(region, mob, goals, 110, 0, 1);
                    test.assertTrue(reference != null && reference.canReach() != layout.equals("blocked"),
                            layout + " " + mob.getType() + " " + goals);
                    if (layout.equals("detour")) checkGaps(reference, origin);
                    if (layout.equals("blocked")) {
                        test.assertTrue(reference.getEndNode().x < origin.getX() + 7, "Crossed a solid wall");
                    }
                    for (String mode : new String[]{"verify", "on"}) {
                        command.apply("walk " + mode);
                        var path = finder.findPath(region, mob, goals, 110, 0, 1);
                        same(reference, path);
                        String report = command.apply("walk");
                        test.assertTrue(report.matches(".*walk " + mode
                                + " \\| columns=[1-9][0-9]* cells=[1-9][0-9]* fallback=0 mismatches=0"), report);
                        command.apply("paths " + mode);
                        same(reference, finder.findPath(region, mob, goals, 110, 0, 1));
                        // For unreachable goals Minecraft reconstructs one candidate per goal before choosing.
                        int candidates = path.canReach() ? 1 : goals.size();
                        String paths = command.apply("paths");
                        String nodes = candidates == 1 ? Integer.toString(path.getNodeCount()) : "[1-9][0-9]*";
                        test.assertTrue(paths.matches(".*paths " + mode + " \\| paths=" + candidates
                                + " nodes=" + nodes + " fallback=0 mismatches=0"), layout + " " + paths);
                        test.assertTrue(command.apply("walk").endsWith("fallback=0 mismatches=0"), "Walk verification");
                        command.apply("paths off");
                    }
                }
                if (!layout.equals("blocked")) {
                    measure(finder, region, mob, mob == pig ? "pig" : "cow", target, layout, command);
                }
            }
        }
        types(test, region, cow, command);
        command.apply("walk off");
    }

    private static void checkGaps(Path path, BlockPos origin) {
        for (int x = 7; x < path.getTarget().getX() - origin.getX(); x += 16) {
            int gap = x % 32 == 7 ? 3 : -3;
            boolean crossed = false;
            for (int i = 0; i < path.getNodeCount(); i++) {
                var node = path.getNode(i);
                if (node.x == origin.getX() + x && Math.abs(node.z - origin.getZ() - gap) <= 1) crossed = true;
            }
            if (!crossed) throw new AssertionError("Missed opening at " + x);
        }
    }

    private static void same(Path expected, Path actual) {
        if (!expected.equals(actual) || expected.getDistToTarget() != actual.getDistToTarget()) {
            throw new AssertionError("Different walking route");
        }
        for (int i = 0; i < expected.getNodeCount(); i++) {
            var a = expected.getNode(i);
            var b = actual.getNode(i);
            if (a.type != b.type || a.costMalus != b.costMalus || a.walkedDistance != b.walkedDistance) {
                throw new AssertionError("Different node type, cost or distance at " + i);
            }
        }
    }

    private static final class Cells extends WalkNodeEvaluator {
        PathType bottom;
        PathType top;
        boolean different;

        @Override public PathType getPathType(PathfindingContext context, int x, int y, int z) {
            return y == 0 ? bottom : top;
        }

        @Override public PathType getPathTypeOfMob(PathfindingContext context, int x, int y, int z, Mob mob) {
            return different ? PathType.FENCE : super.getPathTypeOfMob(context, x, y, z, mob);
        }
    }

    // Force each ordered input pair through the actual Minecraft reducer with a two-cell mob.
    private static void types(GameTestHelper test, PathNavigationRegion region, Mob mob, Function<String, String> command) {
        var cells = new Cells();
        cells.prepare(region, mob);
        try {
            var context = new PathfindingContext(region, mob);
            command.apply("walk on");
            int eligible = 0;
            int fallback = 0;
            var delegated = Set.of(PathType.DOOR_OPEN, PathType.DOOR_WOOD_CLOSED, PathType.RAIL);
            for (int flags = 0; flags < 4; flags++) {
                cells.setCanOpenDoors((flags & 1) != 0);
                cells.setCanPassDoors((flags & 2) != 0);
                for (var a : PathType.values()) {
                    for (var b : PathType.values()) {
                        cells.bottom = a;
                        cells.top = b;
                        var expected = cells.getPathTypeOfMob(context, 0, 0, 0, mob);
                        var actual = WalkColumns.resolve(cells, context, mob, 0, 0, 0, 2);
                        if (expected != actual) throw new AssertionError("Walking column " + a + "/" + b);
                        if (delegated.contains(a) || delegated.contains(b)) fallback++;
                        else eligible++;
                    }
                }
            }
            String report = command.apply("walk");
            test.assertTrue(report.endsWith("on | columns=" + eligible + " cells=" + 2 * eligible
                    + " fallback=" + fallback + " mismatches=0"), report);
            System.out.println("Dust walk types " + report);
            cells.bottom = cells.top = PathType.OPEN;
            cells.different = true;
            command.apply("walk verify");
            test.assertTrue(WalkColumns.resolve(cells, context, mob, 0, 0, 0, 2) == PathType.FENCE
                    && command.apply("walk").endsWith("failed | columns=1 cells=2 fallback=0 mismatches=1"),
                    "Verification must use the original answer and disable the shortcut");
            command.apply("reset");
            test.assertTrue(command.apply("walk").endsWith("off | columns=0 cells=0 fallback=0 mismatches=0"), "Reset");
        } finally {
            cells.done();
        }
    }

    // Time entire searches with reconstruction disabled. Inspect all returned paths outside the measured region.
    private static void measure(PathFinder finder, PathNavigationRegion region, Mob mob, String name,
                                Set<BlockPos> target, String layout, Function<String, String> command) {
        if (!(ManagementFactory.getThreadMXBean() instanceof com.sun.management.ThreadMXBean bean)
                || !bean.isThreadAllocatedMemoryEnabled() || !bean.isThreadCpuTimeEnabled()) return;
        long id = Thread.currentThread().threadId();
        var results = new Path[16];
        command.apply("walk off");
        var expected = finder.findPath(region, mob, target, 110, 0, 1);
        for (int pair = -6; pair < 8; pair++) {
            for (int run = 0; run < 2; run++) {
                String mode = ((pair + run) & 1) == 0 ? "off" : "on";
                command.apply("walk " + mode);
                long bytes = bean.getThreadAllocatedBytes(id);
                long start = bean.getCurrentThreadCpuTime();
                for (int i = 0; i < results.length; i++) results[i] = finder.findPath(region, mob, target, 110, 0, 1);
                long cpu = bean.getCurrentThreadCpuTime() - start;
                long allocated = bean.getThreadAllocatedBytes(id) - bytes;
                for (Path path : results) same(expected, path);
                if (pair >= 0) System.out.printf(
                        "Dust walk mob=%s route=%s pair=%d mode=%s count=%d nodes=%d cpuNs=%d bytes=%d%n",
                        name, layout, pair, mode, results.length, expected.getNodeCount(), cpu, allocated);
            }
        }
    }
}
