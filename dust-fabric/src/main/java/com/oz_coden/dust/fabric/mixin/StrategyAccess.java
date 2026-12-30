package com.oz_coden.dust.fabric.mixin;

import net.minecraft.world.level.chunk.Configuration;
import net.minecraft.world.level.chunk.Strategy;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Invoker;

@Mixin(Strategy.class)
public interface StrategyAccess {
    @Invoker("getConfigurationForPaletteSize")
    Configuration dust$configuration(int size);
}
