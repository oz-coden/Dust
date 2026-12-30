package com.oz_coden.dust.fabric.client.mixin;

import com.oz_coden.dust.fabric.client.SignShadow;
import net.minecraft.client.renderer.blockentity.state.SignRenderState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;

@Mixin(SignRenderState.class)
abstract class SignStateMixin implements SignShadow {
    @Unique private boolean dust$shadow;

    @Override
    public boolean dust$shadow() { return dust$shadow; }

    @Override
    public void dust$shadow(boolean enabled) { dust$shadow = enabled; }
}
