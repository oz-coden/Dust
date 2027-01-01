package com.oz_coden.dust.fabric.mixin;

import com.oz_coden.dust.fabric.ServerOptions;
import com.oz_coden.dust.fabric.WaterFlow;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityFluidInteraction;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.material.FluidState;
import net.minecraft.world.phys.Vec3;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;

@Mixin(EntityFluidInteraction.class)
abstract class WaterFlowMixin {
    @Unique private WaterFlow dust$current;

    @Redirect(method = "update", allow = 1, at = @At(value = "INVOKE",
            target = "Lnet/minecraft/core/BlockPos$MutableBlockPos;immutable()Lnet/minecraft/core/BlockPos;"))
    private BlockPos dust$freeze(BlockPos.MutableBlockPos pos, Entity entity, boolean pushed) {
        // Allocate no cache solely for a position. The first current sample creates it.
        return dust$current != null && ServerOptions.flow() && entity.getClass() == ItemEntity.class
                && entity.level() instanceof ServerLevel level && level.getServer().isSameThread()
                ? dust$current.freeze(pos) : pos.immutable();
    }

    @Redirect(method = "update", allow = 1, at = @At(value = "INVOKE",
            target = "Lnet/minecraft/world/level/material/FluidState;getFlow(Lnet/minecraft/world/level/BlockGetter;"
                    + "Lnet/minecraft/core/BlockPos;)Lnet/minecraft/world/phys/Vec3;"))
    private Vec3 dust$flow(FluidState state, BlockGetter world, BlockPos pos, Entity entity, boolean pushed) {
        if (!ServerOptions.flow() || entity.getClass() != ItemEntity.class || world.getClass() != ServerLevel.class
                || entity.level() != world || !WaterFlow.eligible((ServerLevel) world, pos, state)) return state.getFlow(world, pos);
        if (dust$current == null) dust$current = new WaterFlow();
        return dust$current.sampleEligible((ServerLevel) world, pos, state);
    }
}
