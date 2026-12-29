package com.oz_coden.dust.fabric.mixin;

import com.oz_coden.dust.fabric.ChunkProfile;
import net.minecraft.server.level.ChunkMap;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(ChunkMap.class)
abstract class SubmitTimingMixin {
    // Hook individual submissions so empty queue polls never read the clock.
    @Inject(method = "runGenerationTask", at = @At("HEAD"))
    private void dust$beforeSubmit(CallbackInfo ci) {
        var phases = ChunkProfile.serverPhases();
        if (phases != null) phases.beginSubmit(System.nanoTime());
    }

    @Inject(method = "runGenerationTask", at = @At("RETURN"))
    private void dust$afterSubmit(CallbackInfo ci) {
        var phases = ChunkProfile.serverPhases();
        if (phases != null) phases.endSubmit(System.nanoTime());
    }
}
