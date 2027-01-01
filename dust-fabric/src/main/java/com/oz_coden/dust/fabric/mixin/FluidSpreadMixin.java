package com.oz_coden.dust.fabric.mixin;

import com.oz_coden.dust.fabric.FluidPositions;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.level.material.FlowingFluid;
import net.minecraft.world.level.material.Fluids;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;

@Mixin(FlowingFluid.class)
abstract class FluidSpreadMixin {
    @Redirect(method = {"getSpread", "getSlopeDistance"}, require = 2, allow = 2,
            at = @At(value = "INVOKE",
                    target = "Lnet/minecraft/core/BlockPos;relative(Lnet/minecraft/core/Direction;)Lnet/minecraft/core/BlockPos;"))
    private BlockPos dust$step(BlockPos from, Direction side) {
        return (Object) this == Fluids.WATER || (Object) this == Fluids.LAVA
                ? FluidPositions.step(from, side) : from.relative(side);
    }
}
