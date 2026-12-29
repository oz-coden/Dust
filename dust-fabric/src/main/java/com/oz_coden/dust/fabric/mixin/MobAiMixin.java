package com.oz_coden.dust.fabric.mixin;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import com.oz_coden.dust.fabric.EntityProfile;
import net.minecraft.util.profiling.ProfilerFiller;
import net.minecraft.world.entity.Mob;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(Mob.class)
abstract class MobAiMixin {
    // Observe the single profiler read at the start of the step without allocating a callback.
    @ModifyExpressionValue(method = "serverAiStep", allow = 1, at = @At(value = "INVOKE",
            target = "Lnet/minecraft/util/profiling/Profiler;get()Lnet/minecraft/util/profiling/ProfilerFiller;"))
    private ProfilerFiller dust$aiStep(ProfilerFiller profiler) {
        EntityProfile.aiStep();
        return profiler;
    }
}
