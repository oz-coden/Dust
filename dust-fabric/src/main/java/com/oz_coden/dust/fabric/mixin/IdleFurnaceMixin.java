package com.oz_coden.dust.fabric.mixin;

import com.oz_coden.dust.fabric.ServerOptions;
import net.minecraft.core.BlockPos;
import net.minecraft.core.NonNullList;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.entity.AbstractFurnaceBlockEntity;
import net.minecraft.world.level.block.entity.BlastFurnaceBlockEntity;
import net.minecraft.world.level.block.entity.FurnaceBlockEntity;
import net.minecraft.world.level.block.entity.SmokerBlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(AbstractFurnaceBlockEntity.class)
abstract class IdleFurnaceMixin {
    @Shadow private int litTimeRemaining;
    @Shadow private int cookingTimer;
    @Shadow protected NonNullList<ItemStack> items;

    @Unique private boolean dust$idle() {
        return litTimeRemaining == 0 && cookingTimer == 0
                && (items.get(0) == ItemStack.EMPTY || items.get(1) == ItemStack.EMPTY);
    }

    @Inject(method = "serverTick", at = @At("HEAD"), cancellable = true)
    private static void dust$sleep(ServerLevel level, BlockPos pos, BlockState state,
                                   AbstractFurnaceBlockEntity block, CallbackInfo ci) {
        if (!ServerOptions.get().experiments().furnace()) return;
        var type = block.getClass();
        if ((type == FurnaceBlockEntity.class || type == BlastFurnaceBlockEntity.class || type == SmokerBlockEntity.class)
                && ((IdleFurnaceMixin) (Object) block).dust$idle()) ci.cancel();
    }
}
