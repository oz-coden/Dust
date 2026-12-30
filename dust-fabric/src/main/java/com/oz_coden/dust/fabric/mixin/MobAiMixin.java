package com.oz_coden.dust.fabric.mixin;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import com.oz_coden.dust.fabric.EntityProfile;
import com.oz_coden.dust.fabric.Livestock;
import net.minecraft.util.profiling.ProfilerFiller;
import net.minecraft.world.entity.Mob;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(Mob.class)
abstract class MobAiMixin {
    // Preserve the inactivity timer, then skip before the first profiler section is opened.
    @Inject(method = "serverAiStep", allow = 1, cancellable = true, at = @At(value = "INVOKE",
            target = "Lnet/minecraft/util/profiling/Profiler;get()Lnet/minecraft/util/profiling/ProfilerFiller;"))
    private void dust$pause(CallbackInfo ci) {
        if (Livestock.pause((Mob) (Object) this)) ci.cancel();
    }

    @ModifyExpressionValue(method = "serverAiStep", allow = 1, at = @At(value = "INVOKE",
            target = "Lnet/minecraft/util/profiling/Profiler;get()Lnet/minecraft/util/profiling/ProfilerFiller;"))
    private ProfilerFiller dust$aiStep(ProfilerFiller profiler) {
        EntityProfile.aiStep();
        return profiler;
    }
}
