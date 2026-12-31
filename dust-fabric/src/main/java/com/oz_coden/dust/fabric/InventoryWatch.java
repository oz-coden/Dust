package com.oz_coden.dust.fabric;

import com.oz_coden.dust.server.ServerPolicy;
import java.util.Set;
import net.minecraft.core.Direction;
import net.minecraft.world.CompoundContainer;
import net.minecraft.world.Container;
import net.minecraft.world.RandomizableContainer;
import net.minecraft.world.level.block.entity.*;

/** One negative observation for a hopper input or output. Never retain a neighbouring chunk. */
public final class InventoryWatch {
    public interface Changes {
        int dust$changes();
        Object dust$stamp();
    }

    public interface Pair {
        Container dust$first();
        Container dust$second();
    }

    private static final Set<Class<?>> STORAGE = Set.of(ChestBlockEntity.class, TrappedChestBlockEntity.class,
            BarrelBlockEntity.class, ShulkerBoxBlockEntity.class, DispenserBlockEntity.class, DropperBlockEntity.class);
    private static final Set<Class<?>> MACHINES = Set.of(FurnaceBlockEntity.class, BlastFurnaceBlockEntity.class,
            SmokerBlockEntity.class, BrewingStandBlockEntity.class, HopperBlockEntity.class, CrafterBlockEntity.class,
            DecoratedPotBlockEntity.class, ShelfBlockEntity.class, ChiseledBookShelfBlockEntity.class, JukeboxBlockEntity.class);

    private Object first;
    private Object second;
    private Direction side;
    private ServerPolicy policy;
    private int remaining;

    // Auto mode narrows the enabled input/output watches to proven large storage types.
    public static boolean selected(Container c, ServerPolicy options) {
        if (!options.autoWatch()) return true;
        var type = c.getClass();
        return type == ChestBlockEntity.class || type == TrappedChestBlockEntity.class
                || type == BarrelBlockEntity.class || type == ShulkerBoxBlockEntity.class
                || type == CompoundContainer.class;
    }

    private static boolean eligible(Container c, ServerPolicy options) {
        return selected(c, options) && (STORAGE.contains(c.getClass()) || options.watchMachines() && MACHINES.contains(c.getClass()))
                && !((BlockEntity) c).isRemoved()
                && (!(c instanceof RandomizableContainer loot) || loot.getLootTable() == null);
    }

    // Vanilla resolves the container on every call. Pair wrappers can be recreated every tick.
    public boolean hit(Container c, Direction face, ServerPolicy options) {
        if (remaining <= 0 || policy != options || side != face) return false;
        Container a = c;
        Container b = null;
        if (c.getClass() == CompoundContainer.class) {
            var pair = (Pair) c;
            a = pair.dust$first();
            b = pair.dust$second();
        }
        if (!eligible(a, options) || first != ((Changes) a).dust$stamp()
                || (b == null ? second != null : !eligible(b, options) || second != ((Changes) b).dust$stamp())) {
            remaining = 0;
            return false;
        }
        remaining--;
        return true;
    }

    public boolean prepare(Container c, Direction face, ServerPolicy options) {
        remaining = 0;
        Container a = c;
        Container b = null;
        if (c.getClass() == CompoundContainer.class) {
            var pair = (Pair) c;
            a = pair.dust$first();
            b = pair.dust$second();
            if (!eligible(b, options)) return false;
        }
        if (!eligible(a, options)) return false;
        first = ((Changes) a).dust$stamp();
        second = b == null ? null : ((Changes) b).dust$stamp();
        side = face;
        policy = options;
        return true;
    }

    public void remember(Container c) {
        // Machines can silently edit their stacks. Bound the wait even without setChanged.
        remaining = STORAGE.contains(c.getClass()) || c.getClass() == CompoundContainer.class ? 15 : 3;
    }
}
