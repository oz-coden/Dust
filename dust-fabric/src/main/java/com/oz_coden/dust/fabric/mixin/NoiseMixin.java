package com.oz_coden.dust.fabric.mixin;

import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.oz_coden.dust.fabric.TerrainNoise;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.levelgen.densityfunction.DensityBuffer;
import net.minecraft.world.level.levelgen.densityfunction.DensityVolume;
import net.minecraft.world.level.levelgen.synth.GradientNoise;
import net.minecraft.world.level.levelgen.synth.PerlinNoise;
import net.minecraft.world.level.levelgen.synth.SmearedPerlinNoise;
import org.spongepowered.asm.mixin.Mixin;

@SuppressWarnings("deprecation")
@Mixin({PerlinNoise.class, SmearedPerlinNoise.class})
abstract class NoiseMixin extends GradientNoise {
    private NoiseMixin(RandomSource random) {
        super(random);
    }

    @WrapMethod(method = "addToVolume")
    private void dust$columns(DensityBuffer buffer, DensityVolume volume, double horizontal, double vertical,
                              float amplitude, Operation<Void> original) {
        var session = TerrainNoise.active();
        if (session == null || !session.fill(this, perms, offsetX, offsetY, offsetZ,
                buffer, volume, horizontal, vertical, amplitude, original)) {
            original.call(buffer, volume, horizontal, vertical, amplitude);
        }
    }
}
