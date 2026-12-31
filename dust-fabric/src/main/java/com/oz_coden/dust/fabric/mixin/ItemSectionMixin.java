package com.oz_coden.dust.fabric.mixin;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import com.oz_coden.dust.fabric.FeatureTrial;
import com.oz_coden.dust.fabric.ItemCandidates;
import com.oz_coden.dust.fabric.ServerOptions;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Iterator;
import java.util.List;
import net.minecraft.util.AbortableIterationConsumer;
import net.minecraft.util.ClassInstanceMultiMap;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.level.entity.EntityAccess;
import net.minecraft.world.level.entity.EntitySection;
import net.minecraft.world.phys.AABB;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;

@Mixin(EntitySection.class)
abstract class ItemSectionMixin<T extends EntityAccess> {
    @Shadow @Final private ClassInstanceMultiMap<T> storage;
    @Unique private ItemCandidates.Density dust$density;

    @ModifyExpressionValue(method = "add", allow = 1, at = @At(value = "INVOKE",
            target = "Lnet/minecraft/util/ClassInstanceMultiMap;add(Ljava/lang/Object;)Z"))
    private boolean dust$added(boolean changed, T entity) {
        if (!changed) return false;
        dust$invalidate();
        if (entity instanceof ItemCandidates.Member member) {
            if (dust$density == null) dust$density = new ItemCandidates.Density();
            member.dust$attach(dust$density);
        }
        if (dust$density != null) dust$density.count = storage.size();
        return true;
    }

    @ModifyExpressionValue(method = "remove", allow = 1, at = @At(value = "INVOKE",
            target = "Lnet/minecraft/util/ClassInstanceMultiMap;remove(Ljava/lang/Object;)Z"))
    private boolean dust$removed(boolean changed, T entity) {
        if (!changed) return false;
        dust$invalidate();
        if (dust$density != null) dust$density.count = storage.size();
        if (entity instanceof ItemCandidates.Member member) member.dust$attach(null);
        return true;
    }

    @Unique private List<T> dust$retained;
    @Unique private int dust$limit = -1;

    @Unique private void dust$invalidate() {
        dust$retained = null;
        dust$limit = -1;
    }

    @Unique private List<T> dust$select(ClassInstanceMultiMap<T> storage, int limit) {
        ArrayList<T> retained = null;
        for (T entry : storage) {
            if (entry.getClass() == ItemEntity.class) continue;
            if (limit-- == 0) return null;
            if (retained == null) retained = new ArrayList<>(2);
            retained.add(entry);
        }
        return retained == null ? List.of() : List.copyOf(retained);
    }

    @Redirect(method = "getEntities(Lnet/minecraft/world/phys/AABB;Lnet/minecraft/util/AbortableIterationConsumer;)"
            + "Lnet/minecraft/util/Continuation;", allow = 1, at = @At(value = "INVOKE",
            target = "Lnet/minecraft/util/ClassInstanceMultiMap;iterator()Ljava/util/Iterator;"))
    private Iterator<T> dust$candidates(ClassInstanceMultiMap<T> storage, AABB box, AbortableIterationConsumer<T> sink) {
        var mode = FeatureTrial.CANDIDATES.active();
        if (mode == null) return storage.iterator();
        int count = storage.size();
        var policy = ServerOptions.get();
        if (count < policy.candidateMinimum()) {
            if (mode.verifying() && ItemCandidates.current(box) != null) mode.fallback();
            return storage.iterator();
        }
        var trial = ItemCandidates.current(box);
        if (trial == null) return storage.iterator();
        int limit = count < 16 ? 0 : Math.min(policy.mixedLimit(), count / 4);
        if (dust$limit != limit) {
            dust$retained = dust$select(storage, limit);
            dust$limit = limit;
        }
        if (dust$retained == null) {
            if (trial.verifying()) trial.fallback();
            return storage.iterator();
        }
        if (trial.verifying()) {
            int idx = 0;
            for (T entry : storage) {
                if (entry.getClass() == ItemEntity.class) continue;
                if (idx >= dust$retained.size() || dust$retained.get(idx++) != entry) {
                    trial.mismatch();
                    return storage.iterator();
                }
            }
            if (idx != dust$retained.size()) trial.mismatch();
            else trial.record(storage.size() - idx);
            return storage.iterator();
        }
        return dust$retained.isEmpty() ? Collections.emptyIterator() : dust$retained.iterator();
    }
}
