package com.oz_coden.dust.fabric.mixin;

import com.oz_coden.dust.fabric.BarrelSleep;
import net.minecraft.world.level.block.entity.BarrelBlockEntity;
import net.minecraft.world.level.block.entity.BlockEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(BlockEntity.class)
abstract class BarrelChangeMixin implements BarrelSleep.Changes {
    @Unique private int dust$revision;

    @Override
    public int dust$changes() { return dust$revision; }

    @Inject(method = "setChanged()V", at = @At("HEAD"))
    private void dust$dirty(CallbackInfo ci) {
        if ((Object) this instanceof BarrelBlockEntity) dust$revision++;
    }
}
