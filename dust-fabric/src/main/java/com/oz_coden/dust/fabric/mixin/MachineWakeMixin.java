package com.oz_coden.dust.fabric.mixin;

import com.oz_coden.dust.fabric.MachineSleep;
import net.minecraft.world.level.block.entity.BlockEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(BlockEntity.class)
abstract class MachineWakeMixin {
    @Inject(method = {"setChanged()V", "loadCustomOnly", "loadWithComponents", "setRemoved", "setBlockState", "setLevel"},
            at = @At("HEAD"), require = 6)
    private void dust$wake(CallbackInfo ci) {
        if (MachineSleep.enabled()) MachineSleep.wake((BlockEntity) (Object) this);
    }
}
