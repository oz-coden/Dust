package com.oz_coden.dust.fabric;

import com.oz_coden.dust.server.FeatureTrial;
import java.util.AbstractSet;
import java.util.EnumMap;
import java.util.Iterator;
import java.util.Map;
import java.util.Set;
import java.util.function.Predicate;
import net.minecraft.world.entity.ai.goal.Goal.Flag;
import net.minecraft.world.entity.ai.goal.GoalSelector;
import net.minecraft.world.entity.ai.goal.WrappedGoal;

/** Clean only the selector's own flag map, at the normal point between stop and start. */
public final class GoalLocks extends AbstractSet<Map.Entry<Flag, WrappedGoal>> {
    private static final Flag[] FLAGS = Flag.values();
    private static volatile Class<?> vanillaFilter;

    // Owned by one selector. This view never caches a flag decision or a session.
    private final Map<Flag, WrappedGoal> locks;
    private final Set<Map.Entry<Flag, WrappedGoal>> entries;

    public GoalLocks(Map<Flag, WrappedGoal> locks, Set<Map.Entry<Flag, WrappedGoal>> entries) {
        this.locks = locks;
        this.entries = entries;
    }

    public boolean wraps(Map<Flag, WrappedGoal> map, Set<Map.Entry<Flag, WrappedGoal>> view) {
        return locks == map && entries == view;
    }

    @Override public int size() { return entries.size(); }
    @Override public Iterator<Map.Entry<Flag, WrappedGoal>> iterator() { return entries.iterator(); }

    @Override
    public boolean removeIf(Predicate<? super Map.Entry<Flag, WrappedGoal>> filter) {
        var session = FeatureTrial.GOALS.active();
        if (session == null) return entries.removeIf(filter);
        if (FLAGS.length > Integer.SIZE || !knownFilter(filter)) {
            session.fallback();
            return entries.removeIf(filter);
        }

        int count = locks.size();
        int remove = 0;
        int seen = 0;
        for (Flag flag : FLAGS) {
            var goal = locks.get(flag);
            if (goal == null) continue;
            if (goal.getClass() != WrappedGoal.class) {
                session.fallback();
                return entries.removeIf(filter);
            }
            if (filter.test(Map.entry(flag, goal))) remove |= 1 << flag.ordinal();
            if (++seen == count) break;
        }
        if (seen != count) {
            session.fallback();
            return entries.removeIf(filter);
        }
        session.record(count);
        if (session.verifying()) {
            var expected = new EnumMap<Flag, WrappedGoal>(Flag.class);
            expected.putAll(locks);
            apply(expected, remove);
            boolean changed = entries.removeIf(filter);
            if (changed != (remove != 0) || !same(expected, locks)) session.mismatch();
            return changed;
        }
        apply(locks, remove);
        return remove != 0;
    }

    private static boolean knownFilter(Predicate<?> filter) {
        Class<?> type = filter.getClass();
        if (type == vanillaFilter) return true;
        if (vanillaFilter != null || !type.isHidden() || type.getNestHost() != GoalSelector.class) return false;
        vanillaFilter = type;
        return true;
    }

    private static void apply(Map<Flag, WrappedGoal> locks, int remove) {
        while (remove != 0) {
            locks.remove(FLAGS[Integer.numberOfTrailingZeros(remove)]);
            remove &= remove - 1;
        }
    }

    private static boolean same(Map<Flag, WrappedGoal> expected, Map<Flag, WrappedGoal> actual) {
        if (expected.size() != actual.size()) return false;
        for (Flag flag : FLAGS) if (expected.get(flag) != actual.get(flag)) return false;
        return true;
    }
}
