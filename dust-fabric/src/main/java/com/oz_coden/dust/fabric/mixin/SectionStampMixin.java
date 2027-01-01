package com.oz_coden.dust.fabric.mixin;

import com.oz_coden.dust.minecraft.SectionStamp;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.LevelChunkSection;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(LevelChunkSection.class)
abstract class SectionStampMixin implements SectionStamp {
    @Unique private Object dust$token;
    @Unique private Object[] dust$rest;

    @Override
    public Object dust$restStamp(int x, int y, int z) {
        Object[] rest = dust$rest;
        if (rest == null) dust$rest = rest = new Object[64];
        int i = (y >> 2) * 16 + (z >> 2) * 4 + (x >> 2);
        Object token = rest[i];
        if (token == null) rest[i] = token = new Object();
        return token;
    }

    @Override
    public Object dust$stamp() {
        if (dust$token == null) dust$token = new Object();
        return dust$token;
    }

    @Inject(method = "setBlockState(IIILnet/minecraft/world/level/block/state/BlockState;Z)"
            + "Lnet/minecraft/world/level/block/state/BlockState;", at = @At("HEAD"))
    private void dust$block(int x, int y, int z, BlockState state, boolean lock,
                            CallbackInfoReturnable<BlockState> ci) {
        dust$token = null;
        Object[] rest = dust$rest;
        if (rest == null) return;
        // Invert the shared ItemSleep / ItemSpace halo. A write at y affects centers y-1 through y+2.
        int maxX = Math.min(15, x + 1) >> 2;
        int maxY = Math.min(15, y + 2) >> 2;
        int maxZ = Math.min(15, z + 1) >> 2;
        for (int j = Math.max(0, y - 1) >> 2; j <= maxY; j++) {
            for (int k = Math.max(0, z - 1) >> 2; k <= maxZ; k++) {
                for (int i = Math.max(0, x - 1) >> 2; i <= maxX; i++) {
                    rest[j * 16 + k * 4 + i] = null;
                }
            }
        }
    }

    @Inject(method = {"read", "readBiomes", "fillBiome", "recalcBlockCounts"}, at = @At("HEAD"), require = 4)
    private void dust$replace(CallbackInfo ci) {
        dust$rest = null;
        dust$token = null;
    }

    @Inject(method = "getStates", at = @At("HEAD"))
    private void dust$exposePalette(CallbackInfoReturnable<?> ci) {
        dust$rest = null;
        dust$token = null;
    }
}
