package com.oz_coden.dust.fabric.client.mixin;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.llamalad7.mixinextras.sugar.Local;
import com.oz_coden.dust.fabric.client.DustClient;
import com.oz_coden.dust.fabric.client.WorldOcclusion;
import net.minecraft.client.Camera;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.renderer.blockentity.BlockEntityRenderDispatcher;
import net.minecraft.client.renderer.blockentity.state.BlockEntityRenderState;
import net.minecraft.client.renderer.culling.Frustum;
import net.minecraft.client.renderer.extract.LevelExtractor;
import net.minecraft.client.renderer.feature.ModelFeatureRenderer;
import net.minecraft.client.renderer.state.level.LevelRenderState;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.block.entity.BlockEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(LevelExtractor.class)
abstract class VisibilityMixin {
    @Unique private WorldOcclusion dust$view;

    @Inject(method = "extractVisibleEntities", at = @At("HEAD"))
    private void dust$start(Camera camera, Frustum frustum, DeltaTracker delta, LevelRenderState level, CallbackInfo ci) {
        dust$view = DustClient.beginView(camera);
    }

    @ModifyExpressionValue(method = "extractVisibleEntities", allow = 1, at = @At(value = "INVOKE",
            target = "Lnet/minecraft/client/renderer/extract/LevelExtractor;isEntityVisible("
                    + "Lnet/minecraft/world/entity/Entity;Lnet/minecraft/client/renderer/culling/Frustum;DDDFJ)Z"))
    private boolean dust$frame(boolean visible, @Local Entity candidate) {
        return visible && (dust$view == null || !dust$view.hide(candidate));
    }

    // Only the ordinary section loop. Vanilla already checks for a null snapshot here.
    @WrapOperation(method = "extractVisibleBlockEntities", allow = 1, at = @At(value = "INVOKE", ordinal = 0,
            target = "Lnet/minecraft/client/renderer/blockentity/BlockEntityRenderDispatcher;tryExtractRenderState("
                    + "Lnet/minecraft/world/level/block/entity/BlockEntity;F"
                    + "Lnet/minecraft/client/renderer/feature/ModelFeatureRenderer$CrumblingOverlay;Z)"
                    + "Lnet/minecraft/client/renderer/blockentity/state/BlockEntityRenderState;"))
    private BlockEntityRenderState dust$block(BlockEntityRenderDispatcher dispatcher, BlockEntity block,
            float partialTick, ModelFeatureRenderer.CrumblingOverlay cracks, boolean outline,
            Operation<BlockEntityRenderState> original) {
        if (dust$view != null && cracks == null && !outline && dust$view.hide(block)) return null;
        return original.call(dispatcher, block, partialTick, cracks, outline);
    }

    @Inject(method = "extractVisibleBlockEntities", at = @At("RETURN"))
    private void dust$finish(CallbackInfo ci) {
        DustClient.endView();
        dust$view = null;
    }
}
