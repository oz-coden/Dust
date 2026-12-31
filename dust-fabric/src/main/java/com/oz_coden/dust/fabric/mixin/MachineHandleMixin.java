package com.oz_coden.dust.fabric.mixin;

import com.oz_coden.dust.fabric.MachineSleep;
import net.minecraft.world.level.block.entity.TickingBlockEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(targets = "net.minecraft.world.level.chunk.LevelChunk$RebindableTickingBlockEntityWrapper")
abstract class MachineHandleMixin implements MachineSleep.Handle {
    @Shadow private TickingBlockEntity ticker;

    @Unique private MachineSleep.Binding dust$binding;

    // Only the delegate type is stable. Check the live state and policy on every dispatch.
    @Inject(method = {"<init>", "rebind"}, at = @At("RETURN"))
    private void dust$classify(TickingBlockEntity delegate, CallbackInfo ci) {
        dust$binding = ticker instanceof MachineSleep.Binding b
                && b.dust$machine() instanceof MachineSleep.Device ? b : null;
    }

    @Override public MachineSleep.Binding dust$candidate() {
        return ticker == dust$binding ? dust$binding : null;
    }

    @Inject(method = "rebind", at = @At("HEAD"))
    private void dust$rebound(CallbackInfo ci) {
        if (ticker instanceof MachineSleep.Binding binding) MachineSleep.wake(binding.dust$machine());
    }
}
