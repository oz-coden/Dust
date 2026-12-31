package com.oz_coden.dust.fabric.mixin;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.oz_coden.dust.fabric.ServerOptions;
import net.minecraft.world.entity.ExperienceOrb;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(ExperienceOrb.class)
abstract class ExperienceMixin {
    @Shadow private int count;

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
