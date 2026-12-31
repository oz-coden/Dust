package com.oz_coden.dust.fabric.mixin;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.llamalad7.mixinextras.sugar.Local;
import com.oz_coden.dust.fabric.BarrelSleep;
import com.oz_coden.dust.fabric.BarrelTransfer;
import com.oz_coden.dust.fabric.InventoryWatch;
import com.oz_coden.dust.fabric.HopperRoute;
import com.oz_coden.dust.fabric.ServerOptions;
import com.oz_coden.dust.server.ServerCadence;
import com.oz_coden.dust.server.ServerPolicy;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.Container;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.HopperBlock;
import net.minecraft.world.level.block.entity.Hopper;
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
abstract class HopperMixin implements HopperRoute.Relay {
    @Unique private ServerPolicy dust$line;
    @Unique private int dust$budget;
    @Unique private int dust$delay;

    @Override
    public void dust$traversed(ServerPolicy options) {
        // Refresh the lease, never the countdown: continuous traffic must not starve pickups.
        if (dust$line != options) dust$delay = 0;
        dust$line = options;
        dust$budget = 64;
    }

    @Unique private int dust$wait;

    @Unique private BarrelSleep dust$sleep;
    @Unique private InventoryWatch dust$input;
    @Unique private InventoryWatch dust$output;
    @Unique private HopperRoute dust$route;

    // Vanilla already checked the slot, face and permission. Never batch a machine or a minecart.
    @Inject(method = "tryTakeInItemFromSlot", allow = 1, cancellable = true,
            at = @At(value = "INVOKE", target = "Lnet/minecraft/world/Container;removeItem(II)Lnet/minecraft/world/item/ItemStack;"))
    private static void dust$intake(Hopper hopper, Container source, int slot, Direction side,
                                    CallbackInfoReturnable<Boolean> cir) {
        int limit = ServerOptions.get().intake();
        if (limit > 1 && hopper.getClass() == HopperBlockEntity.class && HopperRoute.storage(source)) {
            cir.setReturnValue(BarrelTransfer.push(source, hopper, null, slot, limit));
        }
    }

    // Preserve the one-tick adjustment for tick order on an empty receiver.
    @ModifyArg(method = "tryMoveInItem", index = 0, allow = 1, at = @At(value = "INVOKE",
            target = "Lnet/minecraft/world/level/block/entity/HopperBlockEntity;setCooldown(I)V"))
    private static int dust$receive(int original) {
        int interval = ServerOptions.get().interval();
        return interval == 8 ? original : Math.max(1, interval + original - 8);
    }

    @Inject(method = "suckInItems", allow = 1, cancellable = true, at = @At(value = "INVOKE",
            target = "Lnet/minecraft/world/level/block/entity/HopperBlockEntity;getSlots("
                    + "Lnet/minecraft/world/Container;Lnet/minecraft/core/Direction;)[I"))
    private static void dust$emptySource(Level level, Hopper hopper, CallbackInfoReturnable<Boolean> cir,
                                         @Local Container source) {
        var options = ServerOptions.get();
        if (!options.watchSources() || !InventoryWatch.selected(source, options) || hopper.getClass() != HopperBlockEntity.class) return;
        var self = (HopperMixin) (Object) hopper;
        if (self.dust$input == null) self.dust$input = new InventoryWatch();
        var watch = self.dust$input;
        if (watch.hit(source, Direction.DOWN, options)) {
            cir.setReturnValue(false);
        } else if (watch.prepare(source, Direction.DOWN, options) && source.isEmpty()) {
            watch.remember(source);
            cir.setReturnValue(false);
        }
    }

    @WrapOperation(method = "ejectItems", allow = 1, at = @At(value = "INVOKE",
            target = "Lnet/minecraft/world/level/block/entity/HopperBlockEntity;isFullContainer("
                    + "Lnet/minecraft/world/Container;Lnet/minecraft/core/Direction;)Z"))
    private static boolean dust$full(Container dest, Direction face, Operation<Boolean> original,
                                     @Local(argsOnly = true) HopperBlockEntity hopper) {
        var options = ServerOptions.get();
        if (!options.watchFull() || !InventoryWatch.selected(dest, options) || hopper.getClass() != HopperBlockEntity.class) return original.call(dest, face);
        var self = (HopperMixin) (Object) hopper;
        if (self.dust$output == null) self.dust$output = new InventoryWatch();
        var watch = self.dust$output;
        if (watch.hit(dest, face, options)) return true;
        boolean supported = watch.prepare(dest, face, options);
        boolean full = original.call(dest, face);
        if (supported && full) watch.remember(dest);
        return full;
    }

    // Vanilla has already updated tickedGameTime and reset the cooldown. Polling can be deferred here.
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
        if (!options.route() || (!options.routeCache() && !options.virtualRoute())) self.dust$route = null;
        if (idle == 1 && !options.wake() && !options.storageSleep() && self.dust$line == null) {
            self.dust$sleep = null;
            self.dust$wait = 0;
            return;
        }
        if (!state.getValue(HopperBlock.ENABLED) || hopper.getLootTable() != null || !hopper.isEmpty()) {
            self.dust$line = null;
            self.dust$sleep = null;
            self.dust$wait = 0;
            return;
        }
        boolean relay = self.dust$line == options && self.dust$budget > 0;
        if (relay) self.dust$budget--;
        else self.dust$line = null;
        if (options.wake() || options.storageSleep()) {
            if (self.dust$sleep == null) self.dust$sleep = new BarrelSleep();
            if (self.dust$sleep.observe(level, pos, options)) {
                self.dust$wait = self.dust$delay = 0;
                if (self.dust$sleep.skip()) ci.cancel();
                return;
            }
        } else {
            self.dust$sleep = null;
        }
        if (relay) {
            self.dust$wait = 0;
            if (self.dust$delay == 0) self.dust$delay = options.relayIdle() - 1;
            else {
                self.dust$delay--;
                ci.cancel();
            }
            return;
        }
        if (idle == 1) self.dust$wait = 0;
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
        var options = ServerOptions.get();
        if (options.route() && destination.getClass() == HopperBlockEntity.class) {
            var self = (HopperMixin) (Object) hopper;
            if (!options.routeCache() && !options.virtualRoute()) self.dust$route = null;
            else if (self.dust$route == null) self.dust$route = new HopperRoute();
            if (HopperRoute.send(level, hopper, (HopperBlockEntity) destination, face, self.dust$route)) {
                cir.setReturnValue(true);
                return;
            }
        }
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
