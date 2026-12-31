package com.oz_coden.dust.fabric.mixin;

import com.oz_coden.dust.fabric.InventoryWatch;
import net.minecraft.world.level.block.entity.BarrelBlockEntity;
import net.minecraft.world.level.block.entity.BlockEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(BlockEntity.class)
abstract class InventoryChangeMixin implements InventoryWatch.Changes {
    @Unique private int dust$revision;
    @Unique private Object dust$token;

    @Override public Object dust$stamp() {
        if (dust$token == null) dust$token = new Object();
        return dust$token;
    }

    @Override
    public int dust$changes() { return dust$revision; }

    @Inject(method = "setChanged()V", at = @At("HEAD"))
    private void dust$dirty(CallbackInfo ci) {
        dust$token = null;
        if ((Object) this instanceof BarrelBlockEntity) dust$revision++;
    }
}
