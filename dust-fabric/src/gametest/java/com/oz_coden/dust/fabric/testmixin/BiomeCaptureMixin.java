package com.oz_coden.dust.fabric.testmixin;

import com.oz_coden.dust.fabric.BiomeTest;
import net.minecraft.world.level.biome.BiomeResolver;
import net.minecraft.world.level.chunk.ChunkAccess;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Test-only access to the exact inputs selected by the terrain generator. */
@Mixin(ChunkAccess.class)
abstract class BiomeCaptureMixin {
    @Inject(method = "fillBiomes", at = @At("HEAD"))
    private void dust$capture(BiomeResolver resolver, CallbackInfo callback) {
        BiomeTest.capture(((ChunkAccess) (Object) this).getPos(), resolver);
    }
}
