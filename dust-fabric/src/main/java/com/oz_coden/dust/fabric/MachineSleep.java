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
    }

    public interface Binding {
        BlockEntity dust$machine();
    }

    public interface Handle {
        Binding dust$candidate();
    }

    private static final IdentityHashMap<BlockEntity, TickingBlockEntity> PARKED = new IdentityHashMap<>();
    private static boolean enabled;
    private static boolean detach;
    private static int remaining;
    private static long parked;
    private static long resumed;

    private MachineSleep() {}

    public static boolean enabled() { return enabled; }
    public static int count() { return PARKED.size(); }
    static boolean sleeping(BlockEntity block) { return PARKED.containsKey(block); }
    public static long parked() { return parked; }
    public static long resumed() { return resumed; }

    static void configure(ServerPolicy.Experiments policy) {
        // Config reload can also disable sleep while machines are detached.
        for (var entry : PARKED.entrySet()) {
            var level = entry.getKey().getLevel();
            if (level != null) level.addBlockEntityTicker(entry.getValue());
        }
        clear();
        enabled = policy.furnace() || policy.brewing() || policy.crafter() || policy.shulker();
        detach = enabled && policy.eventSleep();
        begin();
    }

    static void begin() {
        // Bound the cost of removing entries from a large array-backed list.
        remaining = 256;
    }

    static void clear() {
        PARKED.clear();
        parked = resumed = 0;
        enabled = detach = false;
    }

    static void unload(ServerLevel level) {
        PARKED.keySet().removeIf(machine -> machine.getLevel() == level);
    }

    public static boolean tick(Level level, TickingBlockEntity ticker, Iterator<TickingBlockEntity> cursor) {
        if (!enabled || !(ticker instanceof Handle handle)) return true;
        Binding bound = handle.dust$candidate();
        if (bound == null) return true;
        BlockEntity block = bound.dust$machine();
        if (!(block instanceof Device device) || block.getLevel() != level || !device.dust$idle()
                || !(level instanceof ServerLevel world) || !world.getServer().isSameThread()) return true;
        if (detach && remaining > 0 && !PARKED.containsKey(block)) {
            cursor.remove();
            PARKED.put(block, ticker);
            remaining--;
            parked++;
        }
        return false;
    }

    public static void wake(BlockEntity block) {
        if (!detach || !(block instanceof Device) || !(block.getLevel() instanceof ServerLevel world)
                || !world.getServer().isSameThread()) return;
        var ticker = PARKED.remove(block);
        if (ticker != null) {
            // Vanilla queues additions while iterating. Repeated writes cannot enqueue twice.
            world.addBlockEntityTicker(ticker);
            resumed++;
        }
    }
}
