package com.oz_coden.dust.fabric.mixin;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.llamalad7.mixinextras.sugar.Local;
import com.oz_coden.dust.fabric.UniformPacking;
import net.minecraft.util.BitStorage;
import net.minecraft.world.level.chunk.Palette;
import net.minecraft.world.level.chunk.PalettedContainer;
import net.minecraft.world.level.chunk.Strategy;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(PalettedContainer.class)
abstract class UniformMixin<T> {
    // The container already holds its normal access guard here. Never intercept unpack.
    @WrapOperation(method = "pack", allow = 1, at = @At(value = "INVOKE",
            target = "Lnet/minecraft/world/level/chunk/PalettedContainer;reencodeContents("
                    + "Lnet/minecraft/util/BitStorage;Lnet/minecraft/world/level/chunk/Palette;"
                    + "Lnet/minecraft/world/level/chunk/Palette;)[I"))
    private int[] dust$pack(BitStorage storage, Palette<T> source, Palette<T> target,
                            Operation<int[]> original, @Local(argsOnly = true) Strategy<T> strategy) {
        return UniformPacking.encode(storage, source, target, strategy, original);
    }
}
