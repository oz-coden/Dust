package com.oz_coden.dust.fabric.mixin;

import com.oz_coden.dust.fabric.ItemCandidates;
import java.util.List;
import java.util.function.Predicate;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.EntityGetter;
import net.minecraft.world.phys.AABB;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;

@Mixin(EntityGetter.class)
interface ItemQueryMixin {
    @Redirect(method = "getEntityCollisions", allow = 1, at = @At(value = "INVOKE",
            target = "Lnet/minecraft/world/level/EntityGetter;getEntities(Lnet/minecraft/world/entity/Entity;"
                    + "Lnet/minecraft/world/phys/AABB;Ljava/util/function/Predicate;)Ljava/util/List;"))
    private List<Entity> dust$collisionQuery(EntityGetter world, Entity source, AABB box,
                                             Predicate<? super Entity> filter) {
        return ItemCandidates.query(world, source, box, filter);
    }
}
