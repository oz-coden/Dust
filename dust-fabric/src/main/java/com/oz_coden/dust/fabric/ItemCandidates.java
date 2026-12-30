package com.oz_coden.dust.fabric;

import java.util.List;
import java.util.function.Predicate;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.level.EntityGetter;
import net.minecraft.world.phys.AABB;

/** Scope the shortcut to the fresh, inflated box used by one collision query. */
public final class ItemCandidates {
    private static final ScopedValue<AABB> BOX = ScopedValue.newInstance();

    private ItemCandidates() {}

    public static List<Entity> query(EntityGetter world, Entity source, AABB box, Predicate<? super Entity> filter) {
        var trial = FeatureTrial.CANDIDATES.active();
        if (trial == null || source == null || source.getClass() != ItemEntity.class
                || world.getClass() != ServerLevel.class || source.level() != world
                || !((ServerLevel) world).getServer().isSameThread() || box.getClass() != AABB.class) {
            return world.getEntities(source, box, filter);
        }
        var result = ScopedValue.where(BOX, box).call(() -> world.getEntities(source, box, filter));
        if (trial.verifying()) {
            // Verification keeps the real predicate, including any rule added by another mod.
            for (var hit : result) {
                if (hit.getClass() == ItemEntity.class) {
                    trial.mismatch();
                    break;
                }
            }
        }
        return result;
    }

    public static FeatureTrial.Session current(AABB box) {
        var trial = FeatureTrial.CANDIDATES.active();
        return trial != null && BOX.isBound() && BOX.get() == box ? trial : null;
    }

    public static boolean itemsOnly(Iterable<?> entries) {
        for (var entity : entries) {
            if (entity.getClass() != ItemEntity.class) return false;
        }
        return true;
    }
}
