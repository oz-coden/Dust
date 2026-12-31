package com.oz_coden.dust.fabric.mixin;

import com.oz_coden.dust.fabric.MachineSleep;
import net.minecraft.world.level.block.entity.AbstractFurnaceBlockEntity;
import net.minecraft.world.level.block.entity.BaseContainerBlockEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

// A fuel slot write does not necessarily issue setChanged().
@Mixin({BaseContainerBlockEntity.class, AbstractFurnaceBlockEntity.class})
abstract class SlotWakeMixin {
    @Inject(method = "setItem", at = @At("HEAD"))
    private void dust$write(CallbackInfo ci) {
        if (MachineSleep.enabled()) MachineSleep.wake((BaseContainerBlockEntity) (Object) this);
    }
}
