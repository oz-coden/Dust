package com.oz_coden.dust.fabric.mixin;

import com.llamalad7.mixinextras.injector.v2.WrapWithCondition;
import com.oz_coden.dust.fabric.BiomeUpscale;
import net.minecraft.core.Holder;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.biome.CachedChunkBiomeResolver;
import net.minecraft.world.level.chunk.PalettedContainer;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(CachedChunkBiomeResolver.class)
abstract class BiomeUpscaleMixin {
    @Shadow @Final private Holder<Biome>[] noiseBiomes;
    @Shadow @Final private double[] fiddle;
    @Shadow @Final private int minQuartX;
    @Shadow @Final private int minQuartY;
    @Shadow @Final private int minQuartZ;
    @Shadow private int getIndex(int x, int y, int z) { throw new AssertionError(); }
    @Shadow private static int getFiddleIndex(int index) { throw new AssertionError(); }

    // The pinned call site passes the upper Z bound before the upper Y bound.
    @WrapWithCondition(method = "fillUpscaledBiomes", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/world/level/biome/CachedChunkBiomeResolver;fillWithQuery("
                    + "Lnet/minecraft/world/level/chunk/PalettedContainer;IIIIIIIII)V"), allow = 1)
    private boolean dust$fill(CachedChunkBiomeResolver resolver, PalettedContainer<Holder<Biome>> target,
                              int baseX, int baseY, int baseZ, int x0, int y0, int z0, int x1, int z1, int y1) {
        var session = BiomeUpscale.active();
        if (session == null || resolver != (Object) this || resolver.getClass() != CachedChunkBiomeResolver.class) {
            return true;
        }
        int qx = (baseX + x0 - 2) >> 2;
        int qy = (baseY + y0 - 2) >> 2;
        int qz = (baseZ + z0 - 2) >> 2;
        if (qx != (baseX + x1 - 2) >> 2 || qy != (baseY + y1 - 2) >> 2 || qz != (baseZ + z1 - 2) >> 2) {
            return true;
        }
        var cell = session.acquire();
        if (cell == null) return true;
        try {
            for (int c = 0; c < 8; c++) {
                int index = getIndex(qx - minQuartX + (c >> 2), qy - minQuartY + ((c >> 1) & 1),
                        qz - minQuartZ + (c & 1));
                int offset = getFiddleIndex(index);
                cell.corner(c, index, fiddle[offset], fiddle[offset + 1], fiddle[offset + 2]);
            }
            return session.useOriginal(cell, resolver, noiseBiomes, target, baseX, baseY, baseZ, x0, y0, z0, x1, y1, z1);
        } finally {
            session.release();
        }
    }
}
