package com.oz_coden.dust.fabric.mixin;

import com.oz_coden.dust.fabric.ServerOptions;
import net.minecraft.core.BlockPos;
import net.minecraft.core.NonNullList;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.entity.BrewingStandBlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(BrewingStandBlockEntity.class)
abstract class IdleBrewingMixin {
    @Shadow private int brewTime;
    @Shadow private boolean[] lastPotionCount;
    @Shadow private NonNullList<ItemStack> items;

    @Unique private boolean dust$idle() {
        if (brewTime != 0 || lastPotionCount == null || lastPotionCount.length != 3) return false;
        if (items.get(3) != ItemStack.EMPTY || items.get(4) != ItemStack.EMPTY) return false;
        for (int i = 0; i < 3; i++) {
            if (lastPotionCount[i] || items.get(i) != ItemStack.EMPTY) return false;
        }
        return true;
    }

    @Inject(method = "serverTick", at = @At("HEAD"), cancellable = true)
    private static void dust$sleep(ServerLevel level, BlockPos pos, BlockState state,
                                   BrewingStandBlockEntity block, CallbackInfo ci) {
        if (ServerOptions.get().experiments().brewing() && block.getClass() == BrewingStandBlockEntity.class
                && ((IdleBrewingMixin) (Object) block).dust$idle()) ci.cancel();
    }
}
