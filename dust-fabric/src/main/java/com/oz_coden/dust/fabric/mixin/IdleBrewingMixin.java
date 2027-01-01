package com.oz_coden.dust.fabric.mixin;

import com.oz_coden.dust.fabric.MachineSleep;
import com.oz_coden.dust.fabric.ServerOptions;
import net.minecraft.core.NonNullList;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.entity.BrewingStandBlockEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(BrewingStandBlockEntity.class)
abstract class IdleBrewingMixin implements MachineSleep.Device {
    @Unique private MachineSleep.Group dust$group;
    @Override public MachineSleep.Group dust$group() { return dust$group; }
    @Override public void dust$group(MachineSleep.Group group) { dust$group = group; }

    @Shadow private int brewTime;
    @Shadow private boolean[] lastPotionCount;
    @Shadow private NonNullList<ItemStack> items;

    @Inject(method = "setItems", at = @At("HEAD"))
    private void dust$replace(CallbackInfo ci) {
        if (MachineSleep.enabled()) MachineSleep.wake((net.minecraft.world.level.block.entity.BlockEntity) (Object) this);
    }

    @Override public boolean dust$idle() {
        if (!ServerOptions.get().machines().brewing() || ((Object) this).getClass() != BrewingStandBlockEntity.class) return false;
        if (brewTime != 0 || lastPotionCount == null || lastPotionCount.length != 3) return false;
        if (items.get(3) != ItemStack.EMPTY || items.get(4) != ItemStack.EMPTY) return false;
        for (int i = 0; i < 3; i++) {
            if (lastPotionCount[i] || items.get(i) != ItemStack.EMPTY) return false;
        }
        return true;
    }
}
