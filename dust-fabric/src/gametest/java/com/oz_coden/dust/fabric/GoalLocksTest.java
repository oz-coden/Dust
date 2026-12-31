package com.oz_coden.dust.fabric;

import com.oz_coden.dust.server.FeatureTrial;
import com.oz_coden.dust.server.ServerFeature.Mode;
import com.oz_coden.dust.fabric.testmixin.LockedFlagsAccess;
import java.lang.management.ManagementFactory;
import java.util.EnumMap;
import java.util.EnumSet;
import java.util.function.Function;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.entity.ai.goal.Goal;
import net.minecraft.world.entity.ai.goal.Goal.Flag;
import net.minecraft.world.entity.ai.goal.GoalSelector;
import net.minecraft.world.entity.ai.goal.WrappedGoal;

final class GoalLocksTest {
    private static final Flag[] FLAGS = Flag.values();
    private static final FeatureTrial TRIAL = FeatureTrial.GOALS;

    private GoalLocksTest() {}

    private static final class Script extends Goal {
        private final int id;
        private final StringBuilder events;
        private int ticks;
        private boolean enabled = true;

        Script(int id, StringBuilder events, Flag first, Flag... extra) {
            this.id = id;
            this.events = events;
            setFlags(EnumSet.of(first, extra));
        }

        private void event(char action) {
            if (events != null) events.append(id).append(action);
        }

        @Override public boolean canUse() { event('u'); return enabled; }
        @Override public boolean canContinueToUse() { event('c'); return enabled; }
        @Override public void start() { event('+'); }
        @Override public void stop() { event('-'); }
        @Override public void tick() { event('t'); ticks++; }
    }

    static void check(GameTestHelper test, Function<String, String> command) {
        try {
            String expected = null;
            for (String mode : new String[]{"off", "verify", "on"}) {
                command.apply("goals " + mode);
                var events = new StringBuilder();
                var selector = new GoalSelector();
                var high = new Script(1, events, Flag.MOVE, Flag.LOOK);
                var low = new Script(2, events, Flag.MOVE);
                var other = new Script(3, events, Flag.LOOK, Flag.JUMP);
                var target = new Script(4, events, Flag.TARGET);
                high.enabled = false;
                selector.addGoal(1, high);
                selector.addGoal(2, low);
                selector.addGoal(2, other);
                selector.addGoal(3, target);
                for (int i = 0; i < 32; i++) {
                    high.enabled = (i % 4) == 2;
                    if (i == 8) selector.disableControlFlag(Flag.LOOK);
                    if (i == 13) selector.enableControlFlag(Flag.LOOK);
                    if (i == 19) selector.removeGoal(other);
                    if (i == 24) selector.addGoal(2, other);
                    selector.tick();
                }
                String report = command.apply("goals");
                System.out.println("Dust goal trace " + report);
                test.assertTrue(report.endsWith("fallback=0 mismatches=0"), report);
                test.assertTrue(report.contains(mode.equals("off") ? "passes=0 locks=0" : "passes=31 locks=105 "), report);
                test.assertTrue(high.ticks > 0 && low.ticks > 0 && other.ticks > 0 && target.ticks == 32,
                        "Inactive goal trace");
                if (expected == null) expected = events.toString();
                test.assertTrue(events.toString().equals(expected), "Changed goal decisions " + mode);
            }
            checkStates(test, command);
            checkMobs(test, command);
            measure(test);
        } finally {
            command.apply("goals off");
        }
    }

    private static void checkStates(GameTestHelper test, Function<String, String> command) {
        // Independently enumerate every absent, running and stopped ownership combination.
        for (String mode : new String[]{"off", "verify", "on"}) {
            command.apply("goals " + mode);
            for (int code = 0; code < 81; code++) {
                var selector = new GoalSelector();
                var locks = ((LockedFlagsAccess) selector).dust$locks();
                var kept = new EnumMap<Flag, WrappedGoal>(Flag.class);
                int state = code;
                for (Flag flag : FLAGS) {
                    int owner = state % 3;
                    state /= 3;
                    if (owner == 0) continue;
                    var goal = new WrappedGoal(0, new Script(0, null, flag));
                    goal.start();
                    if (owner == 1) kept.put(flag, goal);
                    else goal.stop();
                    locks.put(flag, goal);
                }
                selector.tick();
                test.assertTrue(locks.size() == kept.size(), "Wrong remaining count " + code);
                for (Flag flag : FLAGS) {
                    test.assertTrue(locks.get(flag) == kept.get(flag), "Changed owner " + code);
                }
            }
            String counts = mode.equals("off") ? "passes=0 locks=0" : "passes=80 locks=216";
            String report = command.apply("goals");
            System.out.println("Dust goal states " + report);
            test.assertTrue(report.endsWith(counts + " fallback=0 mismatches=0"), report);
        }
        // A subclass may implement isRunning with side effects. Never probe it twice.
        for (String mode : new String[]{"verify", "on"}) {
            command.apply("goals " + mode);
            var selector = new GoalSelector();
            var locks = ((LockedFlagsAccess) selector).dust$locks();
            int[] calls = {0};
            locks.put(Flag.MOVE, new WrappedGoal(0, new Script(0, null, Flag.MOVE)) {
                @Override public boolean isRunning() {
                    calls[0]++;
                    return false;
                }
            });
            selector.tick();
            test.assertTrue(calls[0] == 1 && locks.isEmpty(), "Custom owner fallback");
            test.assertTrue(command.apply("goals").endsWith("fallback=1 mismatches=0"), "Missing fallback");
            var owner = new WrappedGoal(0, new Script(0, null, Flag.MOVE));
            locks.put(Flag.MOVE, owner);
            var view = new GoalLocks(locks, locks.entrySet());
            test.assertTrue(!view.removeIf(entry -> false) && locks.get(Flag.MOVE) == owner,
                    "Foreign predicate must control removal");
            test.assertTrue(command.apply("goals").endsWith("fallback=2 mismatches=0"), "Predicate fallback");
            command.apply("reset");
            test.assertTrue(command.apply("goals").endsWith(mode + " | passes=0 locks=0 fallback=0 mismatches=0"),
                    "Reset did not retain mode and clear counters");
        }
    }

    private static void checkMobs(GameTestHelper test, Function<String, String> command) {
        for (String mode : new String[]{"verify", "on"}) {
            command.apply("goals " + mode);
            for (int i = 0; i < 32; i++) {
                var pig = EntityTypes.PIG.create(test.getLevel(), EntitySpawnReason.COMMAND);
                var pos = test.absolutePos(BlockPos.ZERO);
                pig.snapTo(pos.getX(), pos.getY() + 1, pos.getZ(), 0, 0);
                var selector = pig.getGoalSelector();
                var priority = new Script(i, null, Flag.LOOK, Flag.MOVE);
                selector.addGoal(-1, priority);
                selector.tick();
                selector.tick();
                priority.enabled = false;
                selector.tick();
                test.assertTrue(priority.ticks == 2, "Changed live goal frequency");
                pig.discard();
            }
            String report = command.apply("goals");
            System.out.println("Dust pig selectors " + report);
            test.assertTrue(report.matches(".*passes=64 locks=[1-9][0-9]* fallback=0 mismatches=0"), report);
        }
    }

    private static void measure(GameTestHelper test) {
        if (!(ManagementFactory.getThreadMXBean() instanceof com.sun.management.ThreadMXBean bean)
                || !bean.isThreadAllocatedMemoryEnabled() || !bean.isThreadCpuTimeEnabled()) return;
        for (int size : new int[]{0, 1, 2, 3, 4}) {
            var selectors = new GoalSelector[64];
            var actors = new Script[64][size];
            for (int n = 0; n < selectors.length; n++) {
                selectors[n] = new GoalSelector();
                for (int f = 0; f < size; f++) {
                    actors[n][f] = new Script(f, null, FLAGS[f]);
                    selectors[n].addGoal(f, actors[n][f]);
                }
                selectors[n].tick();
            }
            for (int pair = -12; pair < 8; pair++) {
                for (int r = 0; r < 2; r++) {
                    boolean on = ((r + pair) & 1) == 1;
                    TRIAL.start(on ? Mode.ON : Mode.OFF);
                    long bytes = bean.getCurrentThreadAllocatedBytes();
                    long cpu = bean.getCurrentThreadCpuTime();
                    for (int round = 0; round < 256; round++) {
                        if (size == 3) {
                            for (var row : actors) row[0].enabled = (round & 7) < 4;
                        }
                        for (var selector : selectors) selector.tick();
                    }
                    cpu = bean.getCurrentThreadCpuTime() - cpu;
                    bytes = bean.getCurrentThreadAllocatedBytes() - bytes;
                    for (var row : actors) for (var goal : row) {
                        test.assertTrue(goal.ticks == ((size == 3 && goal.id == 0) ? 129 : 257), "Goal skipped");
                        goal.ticks = 1;
                    }
                    if (pair >= 0) System.out.println("Dust goals size=" + size + " pair=" + pair
                            + " mode=" + TRIAL.modeName() + " count=16384 cpuNs=" + cpu + " bytes=" + bytes);
                }
            }
        }
    }
}
