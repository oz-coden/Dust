package com.oz_coden.dust.fabric.mixin;

import com.oz_coden.dust.fabric.MachineSleep;
import com.oz_coden.dust.fabric.ServerOptions;
import net.minecraft.core.NonNullList;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.entity.AbstractFurnaceBlockEntity;
import net.minecraft.world.level.block.entity.BlastFurnaceBlockEntity;
import net.minecraft.world.level.block.entity.FurnaceBlockEntity;
import net.minecraft.world.level.block.entity.SmokerBlockEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(AbstractFurnaceBlockEntity.class)
abstract class IdleFurnaceMixin implements MachineSleep.Device {
    @Shadow private int litTimeRemaining;
    @Shadow private int cookingTimer;
    @Shadow protected NonNullList<ItemStack> items;

    @Inject(method = "setItems", at = @At("HEAD"))
    private void dust$replace(CallbackInfo ci) {
        if (MachineSleep.enabled()) MachineSleep.wake((net.minecraft.world.level.block.entity.BlockEntity) (Object) this);
    }

    @Override public boolean dust$idle() {
        if (!ServerOptions.get().experiments().furnace()) return false;
        Class<?> type = getClass();
        if (type != FurnaceBlockEntity.class && type != BlastFurnaceBlockEntity.class && type != SmokerBlockEntity.class) return false;
        return litTimeRemaining == 0 && cookingTimer == 0
                && (items.get(0) == ItemStack.EMPTY || items.get(1) == ItemStack.EMPTY);
    }
}
