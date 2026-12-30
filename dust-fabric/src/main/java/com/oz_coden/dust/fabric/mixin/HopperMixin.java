package com.oz_coden.dust.fabric.mixin;

import com.llamalad7.mixinextras.sugar.Local;
import com.oz_coden.dust.fabric.BarrelTransfer;
import com.oz_coden.dust.fabric.BarrelSleep;
import com.oz_coden.dust.fabric.ServerOptions;
import com.oz_coden.dust.server.ServerCadence;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.Container;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.HopperBlock;
import net.minecraft.world.level.block.entity.HopperBlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.ModifyArg;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(HopperBlockEntity.class)
abstract class HopperMixin {
    @Unique private int dust$wait;

    @Unique private BarrelSleep dust$sleep;

    // Vanilla has already updated tickedGameTime and reset the cooldown. Entity pickup is independent.
    @Inject(method = "pushItemsTick", allow = 1, cancellable = true, at = @At(value = "INVOKE",
            target = "Lnet/minecraft/world/level/block/entity/HopperBlockEntity;tryMoveItems("
                    + "Lnet/minecraft/world/level/Level;Lnet/minecraft/core/BlockPos;"
                    + "Lnet/minecraft/world/level/block/state/BlockState;"
                    + "Lnet/minecraft/world/level/block/entity/HopperBlockEntity;Ljava/util/function/BooleanSupplier;)Z"))
    private static void dust$idle(Level level, BlockPos pos, BlockState state, HopperBlockEntity hopper, CallbackInfo ci) {
        var options = ServerOptions.get();
        int idle = options.idle();
        if (hopper.getClass() != HopperBlockEntity.class) return;
        var self = (HopperMixin) (Object) hopper;
        if (options.wake() && state.getValue(HopperBlock.ENABLED) && hopper.isEmpty()) {
            if (self.dust$sleep == null) self.dust$sleep = new BarrelSleep();
            if (self.dust$sleep.observe(level, pos, options)) {
                self.dust$wait = 0;
                if (self.dust$sleep.skip()) ci.cancel();
                return;
            }
        } else {
            self.dust$sleep = null;
        }
        if (idle == 1 || !state.getValue(HopperBlock.ENABLED) || !hopper.isEmpty()) self.dust$wait = 0;
        else if (!ServerCadence.waiting(self.dust$wait, idle)) self.dust$wait = idle - 1;
        else {
            self.dust$wait--;
            ci.cancel();
        }
    }

    @ModifyArg(method = "tryMoveItems", index = 0, allow = 1, at = @At(value = "INVOKE",
            target = "Lnet/minecraft/world/level/block/entity/HopperBlockEntity;setCooldown(I)V"))
    private static int dust$interval(int original) {
        int interval = ServerOptions.get().interval();
        return interval == 8 ? original : interval;
    }

    @Inject(method = "ejectItems", cancellable = true, allow = 1, at = @At(value = "INVOKE",
            target = "Lnet/minecraft/world/level/block/entity/HopperBlockEntity;getContainerSize()I"))
    private static void dust$batch(Level level, BlockPos pos, HopperBlockEntity hopper,
                                   CallbackInfoReturnable<Boolean> cir, @Local Container destination,
                                   @Local Direction face) {
        if (hopper.getClass() != HopperBlockEntity.class) return;
        int limit = BarrelTransfer.limit(level, hopper, destination, face);
        if (limit == 1) return;
        for (int slot = 0; slot < hopper.getContainerSize(); slot++) {
            if (BarrelTransfer.push(hopper, destination, face, slot, limit)) {
                cir.setReturnValue(true);
                return;
            }
        }
        cir.setReturnValue(false);
    }
}
