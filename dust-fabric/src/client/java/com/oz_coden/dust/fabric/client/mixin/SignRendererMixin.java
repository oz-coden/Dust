package com.oz_coden.dust.fabric.client.mixin;

import com.llamalad7.mixinextras.sugar.Local;
import com.oz_coden.dust.client.DetailPolicy;
import com.oz_coden.dust.fabric.client.SignShadow;
import net.minecraft.client.renderer.blockentity.AbstractSignRenderer;
import net.minecraft.client.renderer.blockentity.state.SignRenderState;
import net.minecraft.world.item.DyeColor;
import net.minecraft.world.level.block.entity.SignText;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyArg;

@Mixin(AbstractSignRenderer.class)
abstract class SignRendererMixin {
    @ModifyArg(method = "submitSignText", index = 4, allow = 1, at = @At(value = "INVOKE",
            target = "Lnet/minecraft/client/renderer/SubmitNodeCollector;submitText("
                    + "Lcom/mojang/blaze3d/vertex/PoseStack;FFLnet/minecraft/util/FormattedCharSequence;"
                    + "ZLnet/minecraft/client/gui/Font$DisplayMode;IIII)V"))
    private boolean dust$shadow(boolean original, @Local(argsOnly = true) SignRenderState state,
                                @Local(argsOnly = true) SignText text) {
        if (original || !((SignShadow) state).dust$shadow()) return original;
        return DetailPolicy.shadow(true, text.hasGlowingText(), text.getColor() == DyeColor.BLACK);
    }
}
