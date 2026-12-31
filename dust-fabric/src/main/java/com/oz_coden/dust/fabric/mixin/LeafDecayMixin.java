package com.oz_coden.dust.fabric.mixin;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.oz_coden.dust.minecraft.LeafDistance;
import com.oz_coden.dust.fabric.ServerOptions;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.LevelAccessor;
import net.minecraft.world.level.block.LeavesBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.gamerules.GameRules;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(LeavesBlock.class)
abstract class LeafDecayMixin {
    @WrapOperation(method = "tick", allow = 1, at = @At(value = "INVOKE",
            target = "Lnet/minecraft/world/level/block/LeavesBlock;updateDistance(Lnet/minecraft/world/level/block/state/BlockState;Lnet/minecraft/world/level/LevelAccessor;Lnet/minecraft/core/BlockPos;)Lnet/minecraft/world/level/block/state/BlockState;"))
    private BlockState dust$distance(BlockState state, LevelAccessor world, BlockPos pos, Operation<BlockState> original) {
        if (ServerOptions.get().terrain().distance() && world instanceof ServerLevel level
                && BuiltInRegistries.BLOCK.getKey(state.getBlock()).getNamespace().equals("minecraft")) {
            var updated = LeafDistance.resolve(state, level, pos);
            if (updated != null) return updated;
        }
        return original.call(state, world, pos);
    }

    // Only a scheduled transition from supported to unsupported can trigger early decay.
    @Inject(method = "tick", at = @At("RETURN"), allow = 1)
    private void dust$decay(BlockState before, ServerLevel level, BlockPos pos, RandomSource random, CallbackInfo ci) {
        if (!ServerOptions.get().fastLeaves() || before.getValue(LeavesBlock.PERSISTENT)
                || before.getValue(LeavesBlock.DISTANCE) == 7
                || level.getGameRules().get(GameRules.RANDOM_TICK_SPEED) <= 0
                || !BuiltInRegistries.BLOCK.getKey(before.getBlock()).getNamespace().equals("minecraft")) return;
        var after = level.getBlockState(pos);
        if (after == before.setValue(LeavesBlock.DISTANCE, 7) && after.isRandomlyTicking()) {
            com.oz_coden.dust.fabric.LeafBudget.decay(level, pos, after, random);
        }
    }
}
