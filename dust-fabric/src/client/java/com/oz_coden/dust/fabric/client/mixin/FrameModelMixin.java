package com.oz_coden.dust.fabric.client.mixin;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.llamalad7.mixinextras.sugar.Local;
import net.minecraft.client.renderer.entity.state.ItemFrameRenderState;
import net.minecraft.client.renderer.item.CuboidItemModelWrapper;
import net.minecraft.client.renderer.item.ItemModel;
import net.minecraft.client.renderer.item.ItemModelResolver;
import net.minecraft.client.renderer.item.ItemStackRenderState;
import net.minecraft.core.component.DataComponents;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.decoration.GlowItemFrame;
import net.minecraft.world.item.ItemDisplayContext;
import org.spongepowered.asm.mixin.Unique;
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
    @Unique private final java.util.IdentityHashMap<ItemModel, ItemStackRenderState> dust$models = new java.util.IdentityHashMap<>();

    // The renderer is rebuilt at resource reload. Share only the fixed geometry of a simple baked
    // model. Entity state, rotation, light, labels and maps still get fresh extraction each frame.
    @WrapOperation(method = "extractRenderState(Lnet/minecraft/world/entity/decoration/ItemFrame;"
            + "Lnet/minecraft/client/renderer/entity/state/ItemFrameRenderState;F)V", allow = 1, at = @At(value = "INVOKE",
            target = "Lnet/minecraft/client/renderer/item/ItemModelResolver;updateForNonLiving("
                    + "Lnet/minecraft/client/renderer/item/ItemStackRenderState;Lnet/minecraft/world/item/ItemStack;"
                    + "Lnet/minecraft/world/item/ItemDisplayContext;Lnet/minecraft/world/entity/Entity;)V"))
    private void dust$fixed(ItemModelResolver resolver, ItemStackRenderState target, ItemStack stack,
                            ItemDisplayContext context, Entity entity, Operation<Void> original,
                            @Local(argsOnly = true) ItemFrameRenderState state) {
        if (DustClient.cacheFrames() && context == ItemDisplayContext.FIXED && !stack.isEmpty()
                && (entity.getClass() == ItemFrame.class || entity.getClass() == GlowItemFrame.class)
                && stack.getComponentsPatch().isEmpty() && !stack.hasFoil()
                && ((ItemFrame) entity).getFramedMapId(stack) == null) {
            var id = stack.get(DataComponents.ITEM_MODEL);
            var model = id == null ? null : Minecraft.getInstance().getModelManager().getItemModel(id);
            if (model != null && model.getClass() == CuboidItemModelWrapper.class
                    && !((StaticModelAccess) model).dust$animated() && ((StaticModelAccess) model).dust$tints().isEmpty()) {
                var cached = dust$models.get(model);
                if (cached != null) {
                    ((FrameStateAccess) state).dust$item(cached);
                    DustClient.modelHit();
                    return;
                }
                original.call(resolver, target, stack, context, entity);
                if (!target.isEmpty() && !target.isAnimated() && dust$models.size() < 256) dust$models.put(model, target);
                return;
            }
        }
        original.call(resolver, target, stack, context, entity);
    }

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
