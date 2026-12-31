package com.oz_coden.dust.fabric.mixin;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.oz_coden.dust.fabric.CollisionBoxes;
import com.oz_coden.dust.server.FeatureTrial;
import java.util.List;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;

@Mixin(Entity.class)
abstract class CollisionBoxesMixin {
    @WrapOperation(method = "collideWithShapes", allow = 1, at = @At(value = "INVOKE",
            target = "Lnet/minecraft/world/phys/AABB;move(Lnet/minecraft/world/phys/Vec3;)Lnet/minecraft/world/phys/AABB;"))
    private static AABB dust$moveBox(AABB box, Vec3 delta, Operation<AABB> original) {
        var session = FeatureTrial.COLLISIONS.active();
        if (session == null) return original.call(box, delta);
        if (!CollisionBoxes.reusable(box, delta)) {
            if (session.verifying()) session.fallback();
            return original.call(box, delta);
        }
        if (!session.verifying()) return box;
        session.record(1);
        AABB moved = original.call(box, delta);
        if (!box.equals(moved)) session.mismatch();
        return moved;
    }

    @Redirect(method = "collidedWithShapeMovingFrom", allow = 1, at = @At(value = "INVOKE",
            target = "Lnet/minecraft/world/phys/AABB;collidedAlongVector(Lnet/minecraft/world/phys/Vec3;Ljava/util/List;)Z"))
    private boolean dust$intersects(AABB box, Vec3 motion, List<AABB> targets) {
        return CollisionBoxes.intersects(box, motion, targets);
    }
}
