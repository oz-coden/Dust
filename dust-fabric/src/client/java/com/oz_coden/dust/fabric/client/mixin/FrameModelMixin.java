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
import com.oz_coden.dust.client.DetailPolicy.Frame;
import com.oz_coden.dust.fabric.client.FlatIcon;
import net.minecraft.client.renderer.block.BlockModelResolver;
import net.minecraft.client.renderer.block.BlockModelRenderState;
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

    // updateForItemFrame resolves a fixed seed and two flags. The renderer owns all four variants.
    @Unique private BlockModelRenderState[] dust$borders;

    @Unique private final FlatIcon dust$flat = new FlatIcon();

    @Unique
    private static boolean dust$standard(Entity frame) {
        return frame.getClass() == ItemFrame.class || frame.getClass() == GlowItemFrame.class;
    }

    @Unique
    private static Frame dust$detail(ItemFrame frame, ItemStack item) {
        var mode = DustClient.frameDetail();
        if (mode == Frame.VANILLA || item.isEmpty() || frame.isInvisible()
                || !dust$standard(frame)) return Frame.VANILLA;
        var mc = Minecraft.getInstance();
        return DetailPolicy.frame(mode, frame.getFramedMapId(item) != null, mc.player != null && mc.player.isScoping(),
                mc.getEntityRenderDispatcher().distanceToSqr(frame));
    }

    @WrapOperation(method = "extractRenderState(Lnet/minecraft/world/entity/decoration/ItemFrame;"
            + "Lnet/minecraft/client/renderer/entity/state/ItemFrameRenderState;F)V", allow = 1, at = @At(value = "INVOKE",
            target = "Lnet/minecraft/client/renderer/block/BlockModelResolver;updateForItemFrame("
                    + "Lnet/minecraft/client/renderer/block/BlockModelRenderState;ZZ)V"))
    private void dust$border(BlockModelResolver resolver, BlockModelRenderState border, boolean glow, boolean map,
                             Operation<Void> original, @Local(argsOnly = true) ItemFrame frame,
                             @Local(argsOnly = true) ItemFrameRenderState state) {
        boolean hide = DustClient.hideBorder() && dust$standard(frame);
        var mode = DustClient.frameDetail();
        var detail = !hide && !map && !state.item.isEmpty() && (mode == Frame.ICON || mode == Frame.AUTO)
                ? dust$detail(frame, frame.getItem()) : Frame.VANILLA;
        if (DetailPolicy.omitBorder(hide, detail, map, !state.item.isEmpty())) {
            border.clear();
        } else if (DustClient.cacheBorder() && dust$standard(frame)
                && resolver.getClass() == BlockModelResolver.class) {
            if (dust$borders == null) dust$borders = new BlockModelRenderState[4];
            int key = (glow ? 1 : 0) | (map ? 2 : 0);
            var cached = dust$borders[key];
            if (cached == null) {
                original.call(resolver, border, glow, map);
                if (!border.isEmpty()) dust$borders[key] = border;
            } else {
                ((FrameStateAccess) state).dust$frame(cached);
                DustClient.borderHit();
            }
        } else {
            original.call(resolver, border, glow, map);
        }
    }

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
        boolean flat = entity instanceof ItemFrame frame && dust$detail(frame, stack) == Frame.FLAT;
        if ((flat || DustClient.cacheFrames()) && context == ItemDisplayContext.FIXED && !stack.isEmpty()
                && dust$standard(entity)
                && stack.getComponentsPatch().isEmpty() && !stack.hasFoil()
                && ((ItemFrame) entity).getFramedMapId(stack) == null) {
            var id = stack.get(DataComponents.ITEM_MODEL);
            var model = id == null ? null : Minecraft.getInstance().getModelManager().getItemModel(id);
            if (model != null && model.getClass() == CuboidItemModelWrapper.class
                    && !((StaticModelAccess) model).dust$animated() && ((StaticModelAccess) model).dust$tints().isEmpty()) {
                if (flat) {
                    var icon = dust$flat.get(model);
                    if (icon != null) {
                        ((FrameStateAccess) state).dust$item(icon);
                        DustClient.flattened();
                        return;
                    }
                    if (!DustClient.cacheFrames()) {
                        original.call(resolver, target, stack, context, entity);
                        return;
                    }
                }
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
        // Item-only display wins over distance switches, including the aggressive preset.
        if (DustClient.hideBorder() && dust$standard(frame)) return item;
        if (dust$detail(frame, item) == Frame.BORDER) return ItemStack.EMPTY;
        if (!DustClient.skipDistantModels() || item.isEmpty()) return item;
        var dispatcher = Minecraft.getInstance().getEntityRenderDispatcher();
        return DetailPolicy.hide(frame.getFramedMapId(item) != null, dispatcher.distanceToSqr(frame))
                ? ItemStack.EMPTY : item;
    }
}
