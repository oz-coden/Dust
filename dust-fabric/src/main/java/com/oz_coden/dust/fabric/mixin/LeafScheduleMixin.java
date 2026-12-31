package com.oz_coden.dust.fabric.mixin;

import com.llamalad7.mixinextras.injector.v2.WrapWithCondition;
import com.oz_coden.dust.fabric.ServerOptions;
import com.oz_coden.dust.server.LeafBurst;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.block.LeavesBlock;
import net.minecraft.world.level.block.state.BlockState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(ServerLevel.class)
abstract class LeafScheduleMixin {
    @Unique private LeafBurst dust$burst;

    // Only intercept scheduled block ticks after vanilla has confirmed the current block.
    @WrapWithCondition(method = "tickBlock", allow = 1, at = @At(value = "INVOKE",
            target = "Lnet/minecraft/world/level/block/state/BlockState;tick(Lnet/minecraft/server/level/ServerLevel;Lnet/minecraft/core/BlockPos;Lnet/minecraft/util/RandomSource;)V"))
    private boolean dust$spread(BlockState state, ServerLevel level, BlockPos pos, RandomSource random) {
        if (!(state.getBlock() instanceof LeavesBlock leaf)) return true;
        var policy = ServerOptions.get().terrain();
        if (!policy.spread() || !level.getServer().isSameThread()
                || !BuiltInRegistries.BLOCK.getKey(leaf).getNamespace().equals("minecraft")) return true;
        if (dust$burst == null) dust$burst = new LeafBurst();
        int delay = dust$burst.delay(level.getGameTime(), policy.batchSize());
        if (delay == 0 || level.getBlockTicks().hasScheduledTick(pos, leaf)) return true;
        level.scheduleTick(pos.immutable(), leaf, delay);
        return !level.getBlockTicks().hasScheduledTick(pos, leaf);
    }
}
