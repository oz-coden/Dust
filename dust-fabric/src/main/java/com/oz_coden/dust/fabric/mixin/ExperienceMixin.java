package com.oz_coden.dust.fabric.mixin;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.oz_coden.dust.fabric.OrbRest;
import com.oz_coden.dust.fabric.ServerOptions;
import net.minecraft.world.entity.ExperienceOrb;
import net.minecraft.world.entity.player.Player;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(ExperienceOrb.class)
abstract class ExperienceMixin {
    @Shadow private int count;
    @Shadow private Player followingPlayer;

    // Only postpone a periodic merge scan. Movement, lifetime, pickup and attraction still run.
    @Inject(method = "scanForMerges", at = @At("HEAD"), cancellable = true)
    private void dust$rest(CallbackInfo ci) {
        if (ServerOptions.get().restOrbs() && followingPlayer == null
                && OrbRest.skip((ExperienceOrb) (Object) this)) ci.cancel();
    }

    // Only relax the ID bucket for new awards. Keep vanilla value, removal and spatial checks,
    // periodic merges, persistence, pickup delay and per-unit Mending. Never sum XP values.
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
