package com.oz_coden.dust.fabric.client.mixin;

import com.oz_coden.dust.fabric.client.DustClient;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.renderer.GameRenderer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(GameRenderer.class)
abstract class RenderMixin {
    @Inject(method = "extract", at = @At("RETURN"))
    private void dust$extract(DeltaTracker delta, boolean renderLevel, CallbackInfo ci) {
        if (DustClient.active()) DustClient.extract(((GameRenderer) (Object) this).gameRenderState());
    }
}
