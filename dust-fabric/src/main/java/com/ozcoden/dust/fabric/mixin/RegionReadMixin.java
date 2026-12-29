package com.ozcoden.dust.fabric.mixin;

import com.ozcoden.dust.fabric.ChunkObserver;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.chunk.storage.RegionFileStorage;
import net.minecraft.world.level.chunk.storage.RegionStorageInfo;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(RegionFileStorage.class)
abstract class RegionReadMixin {
    @Shadow @Final private RegionStorageInfo info;

    @Inject(method = "read", at = @At("RETURN"))
    private void dust$read(ChunkPos pos, CallbackInfoReturnable<CompoundTag> result) {
        ChunkObserver.regionRead(info, result.getReturnValue() != null);
    }
}
