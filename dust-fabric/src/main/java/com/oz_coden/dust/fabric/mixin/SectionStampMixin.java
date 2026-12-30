package com.oz_coden.dust.fabric.mixin;

import com.oz_coden.dust.fabric.RevisitCache;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.LevelChunkSection;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(LevelChunkSection.class)
abstract class SectionStampMixin implements RevisitCache.Stamp {
    @Unique private Object dust$token;

    @Override
    public Object dust$stamp() {
        if (dust$token == null) dust$token = new Object();
        return dust$token;
    }

    @Inject(method = "setBlockState(IIILnet/minecraft/world/level/block/state/BlockState;Z)"
            + "Lnet/minecraft/world/level/block/state/BlockState;", at = @At("HEAD"))
    private void dust$block(CallbackInfoReturnable<BlockState> ci) {
        dust$token = null;
    }

    @Inject(method = {"read", "readBiomes", "fillBiome", "recalcBlockCounts"}, at = @At("HEAD"), require = 4)
    private void dust$replace(CallbackInfo ci) {
        dust$token = null;
    }

    @Inject(method = "getStates", at = @At("HEAD"))
    private void dust$exposePalette(CallbackInfoReturnable<?> ci) {
        dust$token = null;
    }
}
