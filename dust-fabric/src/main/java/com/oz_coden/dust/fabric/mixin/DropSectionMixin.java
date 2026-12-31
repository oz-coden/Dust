package com.oz_coden.dust.fabric.mixin;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import com.oz_coden.dust.fabric.DropIndex;
import java.util.Collection;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.level.entity.EntityAccess;
import net.minecraft.world.level.entity.EntitySection;
import net.minecraft.world.level.entity.EntityTypeTest;
import net.minecraft.world.phys.AABB;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(EntitySection.class)
abstract class DropSectionMixin {
    @Unique private DropIndex dust$index;
    @Unique private long dust$builtAt = Long.MIN_VALUE;
    @Unique private int dust$generation;

    @Inject(method = "add", at = @At("HEAD"))
    private void dust$add(EntityAccess entity, CallbackInfo ci) {
        if (entity instanceof ItemEntity) dust$index = null;
    }

    @Inject(method = "remove", at = @At("HEAD"))
    private void dust$remove(EntityAccess entity, CallbackInfoReturnable<Boolean> cir) {
        if (entity instanceof ItemEntity) dust$index = null;
    }

    @ModifyExpressionValue(method = "getEntities(Lnet/minecraft/world/level/entity/EntityTypeTest;"
            + "Lnet/minecraft/world/phys/AABB;Lnet/minecraft/util/AbortableIterationConsumer;)Lnet/minecraft/util/Continuation;",
            allow = 1, at = @At(value = "INVOKE",
            target = "Lnet/minecraft/util/ClassInstanceMultiMap;find(Ljava/lang/Class;)Ljava/util/Collection;"))
    private Collection<?> dust$subset(Collection<?> all, EntityTypeTest<?, ?> type, AABB box) {
        if (all.size() < 32 || all.size() > 1024 || !DropIndex.active(box) || type.getBaseClass() != ItemEntity.class) return all;
        if (dust$index == null || dust$index.stale()) {
            // Merging a pile removes entities between searches. Never rebuild per removed member.
            if (dust$builtAt == DropIndex.tick() && dust$generation == DropIndex.generation()) return all;
            dust$builtAt = DropIndex.tick();
            dust$generation = DropIndex.generation();
            dust$index = new DropIndex(all);
        }
        return dust$index.select(all);
    }
}
