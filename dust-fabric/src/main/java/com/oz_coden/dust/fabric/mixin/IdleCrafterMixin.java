package com.oz_coden.dust.fabric.mixin;

import com.oz_coden.dust.fabric.MachineSleep;
import com.oz_coden.dust.fabric.ServerOptions;
import net.minecraft.world.level.block.entity.CrafterBlockEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(CrafterBlockEntity.class)
abstract class IdleCrafterMixin implements MachineSleep.Device {
    @Shadow private int craftingTicksRemaining;

    @Override public boolean dust$idle() {
        return ServerOptions.get().experiments().crafter() && (Object) this instanceof CrafterBlockEntity device
                && device.getClass() == CrafterBlockEntity.class && craftingTicksRemaining == 0;
    }

    @Inject(method = "setCraftingTicksRemaining", at = @At("HEAD"))
    private void dust$countdown(int ticks, CallbackInfo ci) {
        if (ticks > 0 && MachineSleep.enabled()) MachineSleep.wake((CrafterBlockEntity) (Object) this);
    }
}
