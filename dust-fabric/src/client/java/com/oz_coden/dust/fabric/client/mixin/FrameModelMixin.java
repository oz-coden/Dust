package com.oz_coden.dust.fabric.client.mixin;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import com.oz_coden.dust.client.DetailPolicy;
import com.oz_coden.dust.fabric.client.DustClient;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.entity.ItemFrameRenderer;
import net.minecraft.world.entity.decoration.ItemFrame;
import net.minecraft.world.item.ItemStack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(ItemFrameRenderer.class)
abstract class FrameModelMixin {
    // The entity keeps its item. Only the renderer's local stack changes, before model resolution.
    @ModifyExpressionValue(method = "extractRenderState(Lnet/minecraft/world/entity/decoration/ItemFrame;"
            + "Lnet/minecraft/client/renderer/entity/state/ItemFrameRenderState;F)V", allow = 1,
            at = @At(value = "INVOKE", target = "Lnet/minecraft/world/entity/decoration/ItemFrame;"
                    + "getItem()Lnet/minecraft/world/item/ItemStack;"))
    private ItemStack dust$visibleItem(ItemStack item, ItemFrame frame) {
        if (!DustClient.skipDistantModels() || item.isEmpty()) return item;
        var dispatcher = Minecraft.getInstance().getEntityRenderDispatcher();
        return DetailPolicy.hide(frame.getFramedMapId(item) != null, dispatcher.distanceToSqr(frame))
                ? ItemStack.EMPTY : item;
    }
}
