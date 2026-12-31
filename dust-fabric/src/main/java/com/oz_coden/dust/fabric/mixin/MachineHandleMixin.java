package com.oz_coden.dust.fabric.mixin;

import com.oz_coden.dust.fabric.MachineSleep;
import net.minecraft.world.level.block.entity.TickingBlockEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(targets = "net.minecraft.world.level.chunk.LevelChunk$RebindableTickingBlockEntityWrapper")
abstract class MachineHandleMixin implements MachineSleep.Handle {
    @Shadow private TickingBlockEntity ticker;

    @Override public TickingBlockEntity dust$bound() { return ticker; }

    @Inject(method = "rebind", at = @At("HEAD"))
    private void dust$rebound(CallbackInfo ci) {
        if (ticker instanceof MachineSleep.Binding binding) MachineSleep.wake(binding.dust$machine());
    }
}
