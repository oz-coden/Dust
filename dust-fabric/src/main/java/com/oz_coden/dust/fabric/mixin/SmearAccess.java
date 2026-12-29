package com.oz_coden.dust.fabric.mixin;

import net.minecraft.world.level.levelgen.synth.SmearedPerlinNoise;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Invoker;

@SuppressWarnings("deprecation")
@Mixin(SmearedPerlinNoise.class)
public interface SmearAccess {
    @Invoker("computeFudgeY")
    double dust$adjustment(double raw, double fraction);
}
