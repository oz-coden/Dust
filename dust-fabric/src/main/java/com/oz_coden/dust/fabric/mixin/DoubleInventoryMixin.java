package com.oz_coden.dust.fabric.mixin;

import com.oz_coden.dust.fabric.InventoryWatch;
import net.minecraft.world.CompoundContainer;
import net.minecraft.world.Container;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;

@Mixin(CompoundContainer.class)
abstract class DoubleInventoryMixin implements InventoryWatch.Pair {
    @Shadow @Final private Container container1;
    @Shadow @Final private Container container2;

    @Override public Container dust$first() { return container1; }
    @Override public Container dust$second() { return container2; }
}
