package com.oz_coden.dust.fabric;

import com.oz_coden.dust.server.ServerPolicy;
import java.util.IdentityHashMap;
import java.util.Iterator;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.TickingBlockEntity;

/** Only the dedicated server thread can park a registered vanilla ticker.
 * Keep the rebindable handle so the chunk can still replace or remove the device.
 */
public final class MachineSleep {
    public interface Device {
        boolean dust$idle();
        Group dust$group();
        void dust$group(Group group);
    }

    public interface Site {
        Group dust$sleepers();
        void dust$sleepers(Group group);
    }

    /** One counter per level and policy generation. Never references a device, ticker or level. */
    public static final class Group {
        private Object generation = epoch;
        private int count;

        private Group() {}
    }

    public interface Binding {
        BlockEntity dust$machine();
    }

    public interface Handle {
        Binding dust$candidate();
    }

    private static IdentityHashMap<BlockEntity, TickingBlockEntity> parkedTickers = new IdentityHashMap<>();
    private static Object epoch = new Object();
    private static int localCount;
    private static boolean local;
    private static boolean enabled;
    private static boolean events;
    private static boolean detach;
    private static int remaining;
    private static long parked;
    private static long resumed;

    private MachineSleep() {}

    public static boolean enabled() { return enabled; }
    public static int count() { return local ? localCount : parkedTickers.size(); }
    static boolean sleeping(BlockEntity block) {
        if (!local) return parkedTickers.containsKey(block);
        return block instanceof Device device && current(device.dust$group());
    }

    private static boolean current(Group group) {
        return group != null && group.generation == epoch;
    }
    public static long parked() { return parked; }
    public static long resumed() { return resumed; }

    static void configure(ServerPolicy.Machines policy) {
        // Config reload can also disable sleep while machines are detached.
        if (detach) {
            for (var entry : parkedTickers.entrySet()) {
                var level = entry.getKey().getLevel();
                if (level != null) level.addBlockEntityTicker(entry.getValue());
            }
        }
        clear();
        enabled = policy.furnace() || policy.brewing() || policy.crafter() || policy.shulker();
        events = enabled && policy.eventSleep();
        detach = events && policy.detach();
        local = events && policy.local();
        begin();
    }

    static void begin() {
        // Bound the cost of removing entries from a large array-backed list.
        remaining = 256;
    }

    static void clear() {
        // Let a large table go on reload. Clear local markers together without walking the devices.
        if (parked != 0 && !local) parkedTickers = new IdentityHashMap<>();
        if (local) epoch = new Object();
        localCount = 0;
        local = false;
        parked = resumed = 0;
        enabled = events = detach = false;
    }

    static void unload(ServerLevel level) {
        if (level instanceof Site site) {
            var group = site.dust$sleepers();
            if (current(group)) {
                localCount -= group.count;
                group.generation = null;
            }
            site.dust$sleepers(null);
        }
        if (!parkedTickers.isEmpty()) parkedTickers.keySet().removeIf(machine -> machine.getLevel() == level);
    }

    public static boolean tick(Level level, TickingBlockEntity ticker, Iterator<TickingBlockEntity> cursor) {
        if (!enabled || !(ticker instanceof Handle handle)) return true;
        Binding bound = handle.dust$candidate();
        if (bound == null) return true;
        BlockEntity block = bound.dust$machine();
        if (!(block instanceof Device device) || block.getLevel() != level
                || !(level instanceof ServerLevel world) || !world.getServer().isSameThread()) return true;
        // Retain the original list slot. A hopper earlier in this pass can wake the device
        // before its turn, while a later hopper cannot cause a second update.
        if (local) {
            if (!(level instanceof Site site)) return true;
            if (current(device.dust$group())) return false;
            if (!device.dust$idle()) return true;
            // No list removal or bulk register, so the detach budget is unnecessary.
            var group = site.dust$sleepers();
            if (!current(group)) {
                group = new Group();
                site.dust$sleepers(group);
            }
            device.dust$group(group);
            group.count++;
            localCount++;
            parked++;
            return false;
        }
        if (events && !detach && parkedTickers.get(block) == ticker) return false;
        if (!device.dust$idle()) return true;
        if (events && remaining > 0 && !parkedTickers.containsKey(block)) {
            if (detach) cursor.remove();
            parkedTickers.put(block, ticker);
            remaining--;
            parked++;
        }
        return false;
    }

    public static void wake(BlockEntity block) {
        if (!events || !(block instanceof Device device) || !(block.getLevel() instanceof ServerLevel world)
                || !world.getServer().isSameThread()) return;
        if (local) {
            var group = device.dust$group();
            if (current(group)) {
                device.dust$group(null);
                group.count--;
                localCount--;
                resumed++;
            }
            return;
        }
        var ticker = parkedTickers.remove(block);
        if (ticker != null) {
            // Vanilla queues additions while iterating. Repeated writes cannot enqueue twice.
            if (detach) world.addBlockEntityTicker(ticker);
            resumed++;
        }
    }
}
