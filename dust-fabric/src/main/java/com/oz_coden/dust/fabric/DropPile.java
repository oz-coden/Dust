package com.oz_coden.dust.fabric;

import java.util.List;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.item.ItemEntity;

/** Optional eager coalescing. Never create stacks, discard entities or set their metadata here. */
public final class DropPile {
    public interface Member {
        boolean dust$eligible();
        void dust$pair(ItemEntity other);
    }

    private static long merged;
    private DropPile() {}
    static long merged() { return merged; }
    static void reset() { merged = 0; }

    private static boolean plain(ItemEntity item) {
        return item.getClass() == ItemEntity.class && ((Member) item).dust$eligible()
                && item.getItem().getComponentsPatch().isEmpty();
    }

    public static boolean compact(ItemEntity source, List<ItemEntity> matches) {
        if (matches.size() < 15 || matches.size() > 1023 || !(source.level() instanceof ServerLevel level)
                || !level.getServer().isSameThread() || !plain(source)) return false;
        var stack = source.getItem();
        int max = stack.getMaxStackSize();
        int count = stack.getCount();
        if (max > 64 || count <= 0 || count * 2 > max) return false;
        // Validate the entire group before the first mutation. This is deliberately stricter
        // than vanilla and never groups through a wall or across a pickup target.
        for (var item : matches) {
            if (item == source || !plain(item) || item.level() != level || item.getItem().getItem() != stack.getItem()
                    || item.getItem().getCount() != count || item.getX() != source.getX()
                    || item.getY() != source.getY() || item.getZ() != source.getZ()) return false;
        }
        ItemEntity current = source;
        for (var next : matches) {
            if (current.getItem().getCount() + count > max) {
                current = next;
                continue;
            }
            if (!plain(current) || !plain(next)) break;
            ((Member) current).dust$pair(next);
            if (current.isRemoved()) current = next;
            else if (!next.isRemoved()) break;
            merged++;
        }
        return true;
    }
}
