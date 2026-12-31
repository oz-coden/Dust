package com.oz_coden.dust.fabric;

import com.oz_coden.dust.server.ServerPolicy;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.world.entity.item.ItemEntity;

/** Narrow the result of a single search. Never mutate a list owned by Minecraft or another hook. */
public final class DropDensity {
    private DropDensity() {}

    public static List<ItemEntity> limit(ItemEntity source, List<ItemEntity> found, ServerPolicy policy) {
        if (source.getClass() != ItemEntity.class) return found;
        int neighbours = 0;
        var type = source.getItem().getItem();
        for (var candidate : found) {
            if (candidate.getClass() == ItemEntity.class && candidate.getItem().getItem() == type
                    && ++neighbours >= 12) return found;
        }
        int range = policy.effectiveRange(neighbours);
        if (range == policy.dropRange()) return found;
        var box = source.getBoundingBox().inflate(0.5 * range, 0, 0.5 * range);
        List<ItemEntity> narrowed = null;
        for (int i = 0; i < found.size(); i++) {
            var candidate = found.get(i);
            if (box.intersects(candidate.getBoundingBox())) {
                if (narrowed != null) narrowed.add(candidate);
            } else if (narrowed == null) {
                narrowed = new ArrayList<>(found.subList(0, i));
            }
        }
        return narrowed == null ? found : narrowed;
    }
}
