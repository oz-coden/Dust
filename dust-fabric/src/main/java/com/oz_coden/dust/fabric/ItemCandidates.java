package com.oz_coden.dust.fabric;

import com.oz_coden.dust.server.FeatureTrial;
import java.util.List;
import java.util.function.Predicate;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.level.EntityGetter;
import net.minecraft.world.phys.AABB;

/** Scope the shortcut to the fresh, inflated box used by one collision query. */
public final class ItemCandidates {
    // Only the server thread dispatches this query. Avoid allocating a carrier and
    // a capturing lambda for each test. Never retain a box after the outer call.
    private static final class Scope { AABB box; }
    private static final ThreadLocal<Scope> ACTIVE = ThreadLocal.withInitial(Scope::new);

    public static final class Density { public int count; }

    public interface Member {
        void dust$attach(Density density);
        boolean dust$sparse(int minimum);
    }

    private ItemCandidates() {}

    public static List<Entity> query(EntityGetter world, Entity source, AABB box, Predicate<? super Entity> filter) {
        var trial = FeatureTrial.CANDIDATES.active();
        if (trial == null || source == null || source.getClass() != ItemEntity.class
                // Sparse sources can still touch dense neighbours. Vanilla visits both.
                || (!trial.verifying() && source instanceof Member member
                    && member.dust$sparse(ServerOptions.candidateMinimum()))
                || world.getClass() != ServerLevel.class || source.level() != world
                || !((ServerLevel) world).getServer().isSameThread() || box.getClass() != AABB.class) {
            return world.getEntities(source, box, filter);
        }
        var scope = ACTIVE.get();
        var previous = scope.box;
        List<Entity> result;
        scope.box = box;
        try {
            result = world.getEntities(source, box, filter);
        } finally {
            scope.box = previous;
        }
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
        return current(box, FeatureTrial.CANDIDATES.active());
    }

    public static FeatureTrial.Session current(AABB box, FeatureTrial.Session trial) {
        return trial != null && box != null && ACTIVE.get().box == box ? trial : null;
    }
}
