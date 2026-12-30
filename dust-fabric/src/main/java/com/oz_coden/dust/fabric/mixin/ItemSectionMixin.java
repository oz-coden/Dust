package com.oz_coden.dust.fabric.mixin;

import com.oz_coden.dust.fabric.ItemCandidates;
import java.util.Collections;
import java.util.Iterator;
import net.minecraft.util.AbortableIterationConsumer;
import net.minecraft.util.ClassInstanceMultiMap;
import net.minecraft.world.level.entity.EntityAccess;
import net.minecraft.world.level.entity.EntitySection;
import net.minecraft.world.phys.AABB;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.Redirect;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(EntitySection.class)
abstract class ItemSectionMixin<T extends EntityAccess> {
    // Zero means unknown. Membership changes include moves across section boundaries.
    @Unique private byte dust$composition;

    @Inject(method = "add", at = @At("HEAD"), allow = 1)
    private void dust$adding(T entity, CallbackInfo ci) {
        dust$composition = 0;
    }

    @Inject(method = "remove", at = @At("HEAD"), allow = 1)
    private void dust$removing(T entity, CallbackInfoReturnable<Boolean> cir) {
        dust$composition = 0;
    }

    @Redirect(method = "getEntities(Lnet/minecraft/world/phys/AABB;Lnet/minecraft/util/AbortableIterationConsumer;)"
            + "Lnet/minecraft/util/Continuation;", allow = 1, at = @At(value = "INVOKE",
            target = "Lnet/minecraft/util/ClassInstanceMultiMap;iterator()Ljava/util/Iterator;"))
    private Iterator<T> dust$candidates(ClassInstanceMultiMap<T> storage, AABB box, AbortableIterationConsumer<T> sink) {
        var trial = ItemCandidates.current(box);
        if (trial == null) return storage.iterator();
        if (dust$composition == 0) {
            dust$composition = (byte) (ItemCandidates.itemsOnly(storage) ? 1 : -1);
        }
        if (trial.verifying()) {
            if ((dust$composition > 0) != ItemCandidates.itemsOnly(storage)) trial.mismatch();
            else if (dust$composition > 0) trial.record(storage.size());
            else trial.fallback();
        } else if (dust$composition > 0) {
            return Collections.emptyIterator();
        }
        return storage.iterator();
    }
}
