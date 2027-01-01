package com.oz_coden.dust.fabric.mixin;

import com.oz_coden.dust.fabric.MachineSleep;
import com.oz_coden.dust.fabric.ServerOptions;
import net.minecraft.world.level.block.entity.ShulkerBoxBlockEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(ShulkerBoxBlockEntity.class)
abstract class IdleShulkerMixin implements MachineSleep.Device {
    @Unique private MachineSleep.Group dust$group;
    @Override public MachineSleep.Group dust$group() { return dust$group; }
    @Override public void dust$group(MachineSleep.Group group) { dust$group = group; }

    @Shadow private int openCount;
    @Shadow private float progress;
    @Shadow private float progressOld;

    @Override public boolean dust$idle() {
        return ServerOptions.get().machines().shulker() && (Object) this instanceof ShulkerBoxBlockEntity device
                && device.getClass() == ShulkerBoxBlockEntity.class && openCount == 0
                && progress == 0 && progressOld == 0
                && device.getAnimationStatus() == ShulkerBoxBlockEntity.AnimationStatus.CLOSED;
    }

    @Inject(method = "triggerEvent", at = @At("HEAD"))
    private void dust$lid(int event, int count, CallbackInfoReturnable<Boolean> cir) {
        if (event == 1 && MachineSleep.enabled()) MachineSleep.wake((ShulkerBoxBlockEntity) (Object) this);
    }
}
