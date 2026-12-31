package com.oz_coden.dust.fabric.client.mixin;

import net.minecraft.client.renderer.entity.state.ItemFrameRenderState;
import net.minecraft.client.renderer.item.ItemStackRenderState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Mutable;
import org.spongepowered.asm.mixin.gen.Accessor;

@Mixin(ItemFrameRenderState.class)
public interface FrameStateAccess {
    @Mutable @Accessor("item") void dust$item(ItemStackRenderState state);
}
