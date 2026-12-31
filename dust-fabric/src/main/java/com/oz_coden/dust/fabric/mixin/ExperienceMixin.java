package com.oz_coden.dust.fabric.mixin;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.oz_coden.dust.fabric.OrbRest;
import com.oz_coden.dust.fabric.ServerOptions;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.ExperienceOrb;
import net.minecraft.world.entity.MoverType;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(ExperienceOrb.class)
abstract class ExperienceMixin {
    @Shadow private int count;
    @Shadow private Player followingPlayer;
    @Shadow private int age;
    @Shadow private void setValue(int value) { throw new AssertionError(); }

    // Combine only single-unit awards. Updating the value of a multi-unit orb would multiply XP.
    @Inject(method = "tryMergeToExisting", at = @At("HEAD"), cancellable = true)
    private static void dust$combine(ServerLevel level, Vec3 pos, int value, CallbackInfoReturnable<Boolean> cir) {
        if (!ServerOptions.get().combineXp() || value <= 0 || value >= 1024) return;
        for (var orb : level.getEntitiesOfClass(ExperienceOrb.class, AABB.ofSize(pos, 1, 1, 1))) {
            if (orb.getClass() != ExperienceOrb.class || orb.isRemoved()) continue;
            var unit = (ExperienceMixin) (Object) orb;
            int old = orb.getValue();
            if (unit.count != 1 || unit.followingPlayer != null || old < 1 || old > 1024 - value) continue;
            unit.setValue(old + value);
            unit.age = 0;
            cir.setReturnValue(true);
            return;
        }
    }

    @WrapOperation(method = "tick", allow = 1, at = @At(value = "INVOKE",
            target = "Lnet/minecraft/world/entity/ExperienceOrb;move(Lnet/minecraft/world/entity/MoverType;"
                    + "Lnet/minecraft/world/phys/Vec3;)V"))
    private void dust$floor(ExperienceOrb orb, MoverType type, Vec3 velocity, Operation<Void> original) {
        if (ServerOptions.get().groundXp() && followingPlayer == null && type == MoverType.SELF
                && OrbRest.ground(orb, velocity)) return;
        original.call(orb, type, velocity);
    }

    // Only postpone a periodic merge scan. Movement, lifetime, pickup and attraction still run.
    @Inject(method = "scanForMerges", at = @At("HEAD"), cancellable = true)
    private void dust$rest(CallbackInfo ci) {
        if (ServerOptions.get().restOrbs() && followingPlayer == null
                && OrbRest.skip((ExperienceOrb) (Object) this)) ci.cancel();
    }

    // Only relax the ID bucket for new awards. Keep vanilla value, removal and spatial checks,
    // periodic merges, persistence, pickup delay and per-unit Mending. This switch alone never sums XP values.
    @WrapOperation(method = "lambda$tryMergeToExisting$0", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/world/entity/ExperienceOrb;canMerge(Lnet/minecraft/world/entity/ExperienceOrb;II)Z"))
    private static boolean dust$award(ExperienceOrb orb, int bucket, int value, Operation<Boolean> original) {
        if (ServerOptions.get().xpGroup() && orb.getClass() == ExperienceOrb.class) {
            int units = ((ExperienceMixin) (Object) orb).count;
            if (units <= 0 || units >= 64) return false;
            bucket = orb.getId();
        }
        return original.call(orb, bucket, value);
    }
}
