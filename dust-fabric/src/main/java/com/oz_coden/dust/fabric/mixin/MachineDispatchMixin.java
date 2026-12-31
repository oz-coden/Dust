package com.oz_coden.dust.fabric.mixin;

import com.llamalad7.mixinextras.injector.v2.WrapWithCondition;
import com.llamalad7.mixinextras.sugar.Local;
import com.oz_coden.dust.fabric.MachineSleep;
import java.util.Iterator;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.entity.TickingBlockEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(Level.class)
abstract class MachineDispatchMixin {
    @WrapWithCondition(method = "tickBlockEntities", allow = 1, at = @At(value = "INVOKE",
            target = "Lnet/minecraft/world/level/block/entity/TickingBlockEntity;tick()V"))
    private boolean dust$dispatch(TickingBlockEntity ticker, @Local Iterator<TickingBlockEntity> cursor) {
        return MachineSleep.tick((Level) (Object) this, ticker, cursor);
    }
}
