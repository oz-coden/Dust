package com.oz_coden.dust.fabric;

import com.oz_coden.dust.fabric.testmixin.PathAccess;
import java.lang.management.ManagementFactory;
import java.util.Set;
import java.util.function.Function;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.level.PathNavigationRegion;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.pathfinder.Node;
import net.minecraft.world.level.pathfinder.Path;
import net.minecraft.world.level.pathfinder.PathFinder;
import net.minecraft.world.level.pathfinder.WalkNodeEvaluator;

final class MobPathTest {
    private static final BlockPos TARGET = new BlockPos(-23, 61, 19);
    private static volatile Path result;

    private MobPathTest() {}

    private static Node chain(int count) {
        Node last = null;
        for (int i = 0; i < count; i++) {
            // Repeated coordinates distinguish object identity from coordinate equality.
            Node next = new Node(i % 7, -12, -i % 5);
            next.cameFrom = last;
            last = next;
        }
        return last;
    }

    static void check(GameTestHelper test, Function<String, String> command) {
        var finder = (PathAccess) new PathFinder(new WalkNodeEvaluator(), 256);
        for (int size : new int[]{1, 2, 4, 9, 10, 11, 16, 32, 63, 128, 257, 512, 4096}) {
            var end = chain(size);
            for (boolean reached : new boolean[]{false, true}) {
                command.apply("paths off");
                var reference = finder.dust$invokePath(end, TARGET, reached);
                command.apply("paths verify");
                var checked = finder.dust$invokePath(end, TARGET, reached);
                expect(test, command, "verify", size);
                command.apply("paths on");
                var actual = finder.dust$invokePath(end, TARGET, reached);
                expect(test, command, "on", size);
                test.assertTrue(MobPaths.identical(reference, checked) && MobPaths.identical(reference, actual),
                        "Reconstructed nodes, target or reachability changed");
                actual.replaceNode(0, new Node(2, 2, 2));
                actual.advance();
                actual.truncateNodes(size - 1);
                test.assertTrue(actual.getNodeCount() == size - 1 && reference.getNodeCount() == size
                        && reference.getNextNodeIndex() == 0 && checked.getNode(0) == reference.getNode(0),
                        "Path lists must remain separately mutable");
            }
        }

        command.apply("reset");
        var oversized = chain(4097);
        test.assertTrue(finder.dust$invokePath(oversized, TARGET, false).getNodeCount() == 4097
                && command.apply("paths").endsWith("on | paths=0 nodes=0 fallback=1 mismatches=0"), "Route fallback");
        var cycle = chain(2);
        cycle.cameFrom.cameFrom = cycle;
        test.assertTrue(MobPaths.build(cycle, TARGET, false) == null, "Unbounded traversal");
        command.apply("paths verify");
        var different = finder.dust$invokePath(chain(2), TARGET, false);
        test.assertTrue(MobPaths.assemble(chain(2), TARGET, false, args -> different) == different
                && command.apply("paths").contains("paths failed |") && command.apply("paths").endsWith("mismatches=1"),
                "Verification must return the original route and disable on mismatch");
        command.apply("reset");
        test.assertTrue(command.apply("paths").endsWith("off | paths=0 nodes=0 fallback=0 mismatches=0"), "Reset");
        realRoutes(test, command);
        measure(finder, command);
        command.apply("paths off");
    }

    private static void expect(GameTestHelper test, Function<String, String> command, String mode, int size) {
        String state = command.apply("paths");
        test.assertTrue(state.endsWith(mode + " | paths=1 nodes=" + size + " fallback=0 mismatches=0"), state);
    }

    private static void realRoutes(GameTestHelper test, Function<String, String> command) {
        var level = test.getLevel();
        var origin = test.absolutePos(BlockPos.ZERO).above(20);
        var mob = EntityTypes.PIG.create(level, EntitySpawnReason.COMMAND);
        test.assertTrue(mob != null, "Missing test mob");
        mob.snapTo(origin.getX() + 0.5, origin.getY(), origin.getZ() + 0.5, 0, 0);
        mob.setOnGround(true);
        for (int x = -2; x <= 14; x++) {
            for (int z = -3; z <= 3; z++) {
                level.setBlock(origin.offset(x, -1, z), Blocks.STONE.defaultBlockState(), 2);
            }
        }
        for (int y = 0; y <= 3; y++) level.setBlock(origin.offset(6, y, 0), Blocks.STONE.defaultBlockState(), 2);
        var region = new PathNavigationRegion(level, origin.offset(-8, -8, -8), origin.offset(20, 8, 8));
        for (int x : new int[]{12, 6}) {
            var goals = Set.of(origin.offset(x, 0, 0));
            Path reference = null;
            for (String mode : new String[]{"off", "verify", "on"}) {
                command.apply("paths " + mode);
                var finder = new PathFinder(new WalkNodeEvaluator(), 512);
                finder.setCaptureDebug(() -> true);
                var route = finder.findPath(region, mob, goals, 32.0f, 0, 1.0f);
                test.assertTrue(route != null && route.canReach() == (x == 12) && route.debugData() != null,
                        "Unexpected route to " + x + " in " + mode);
                if (reference == null) reference = route;
                else {
                    expect(test, command, mode, route.getNodeCount());
                    test.assertTrue(reference.sameAs(route) && reference.getTarget().equals(route.getTarget())
                            && reference.getDistToTarget() == route.getDistToTarget(), "Changed walk route");
                }
            }
        }
    }

    // Alternate order and keep all measurements diagnostic. Never gate CI on a timing difference.
    private static void measure(PathAccess finder, Function<String, String> command) {
        if (!(ManagementFactory.getThreadMXBean() instanceof com.sun.management.ThreadMXBean bean)
                || !bean.isThreadAllocatedMemoryEnabled() || !bean.isThreadCpuTimeEnabled()) return;
        long id = Thread.currentThread().threadId();
        for (int size : new int[]{4, 16, 64, 256}) {
            var end = chain(size);
            int count = 65536 / size;
            for (int pair = -6; pair < 8; pair++) {
                for (int run = 0; run < 2; run++) {
                    String mode = ((pair + run) & 1) == 0 ? "off" : "on";
                    command.apply("paths " + mode);
                    long bytes = bean.getThreadAllocatedBytes(id);
                    long start = bean.getCurrentThreadCpuTime();
                    for (int i = 0; i < count; i++) {
                        var path = finder.dust$invokePath(end, TARGET, true);
                        if (path.getNodeCount() != size || path.getEndNode() != end) throw new AssertionError("Path");
                        result = path;
                    }
                    long cpu = bean.getCurrentThreadCpuTime() - start;
                    long allocated = bean.getThreadAllocatedBytes(id) - bytes;
                    if (pair >= 0) System.out.printf("Dust paths size=%d pair=%d mode=%s count=%d cpuNs=%d bytes=%d%n",
                            size, pair, mode, count, cpu, allocated);
                }
            }
        }
        result = null;
    }
}
