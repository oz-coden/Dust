package com.oz_coden.dust.fabric.testmixin;

import com.oz_coden.dust.fabric.NoiseTest;
import net.minecraft.world.level.levelgen.densityfunction.DensityBuffer;
import net.minecraft.world.level.levelgen.densityfunction.DensityVolume;
import net.minecraft.world.level.levelgen.synth.PerlinNoise;
import net.minecraft.world.level.levelgen.synth.SmearedPerlinNoise;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Copy inputs during control generation, before a layer updates the accumulator. */
@SuppressWarnings("deprecation")
@Mixin({PerlinNoise.class, SmearedPerlinNoise.class})
abstract class NoiseCaptureMixin {
    @Inject(method = "addToVolume", at = @At("HEAD"))
    private void dust$capture(DensityBuffer buffer, DensityVolume volume, double horizontal, double vertical,
                              float amplitude, CallbackInfo callback) {
        NoiseTest.capture((PerlinNoise) (Object) this, buffer, volume, horizontal, vertical, amplitude);
    }
}
