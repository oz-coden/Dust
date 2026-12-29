package com.oz_coden.dust.fabric.mixin;

import com.llamalad7.mixinextras.sugar.Share;
import com.llamalad7.mixinextras.sugar.ref.LocalRef;
import com.oz_coden.dust.fabric.ChunkObserver;
import com.oz_coden.dust.fabric.ChunkProfile;
import com.oz_coden.dust.monitor.ChunkTimings.Mark;
import com.oz_coden.dust.monitor.ChunkTimings.Stage;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.chunk.storage.RegionFileStorage;
import net.minecraft.world.level.chunk.storage.RegionStorageInfo;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(RegionFileStorage.class)
abstract class RegionStorageMixin {
    @Shadow @Final private RegionStorageInfo info;

    @Inject(method = "read", at = @At("HEAD"))
    private void dust$beforeRead(CallbackInfoReturnable<CompoundTag> callback, @Share("read") LocalRef<Mark> mark) {
        if ("chunk".equals(info.type())) mark.set(ChunkProfile.begin());
    }

    @Inject(method = "read", at = @At("RETURN"))
    private void dust$read(CallbackInfoReturnable<CompoundTag> result, @Share("read") LocalRef<Mark> mark) {
        boolean found = result.getReturnValue() != null;
        ChunkProfile.finish(mark.get(), found ? Stage.REGION_READ : Stage.REGION_EMPTY);
        ChunkObserver.regionRead(info, found);
    }

    @Inject(method = "write", at = @At("HEAD"))
    private void dust$beforeWrite(ChunkPos pos, CompoundTag data, CallbackInfo callback,
                                  @Share("write") LocalRef<Mark> mark) {
        if (data != null && "chunk".equals(info.type())) mark.set(ChunkProfile.begin());
    }

    @Inject(method = "write", at = @At("RETURN"))
    private void dust$afterWrite(CallbackInfo callback, @Share("write") LocalRef<Mark> mark) {
        ChunkProfile.finish(mark.get(), Stage.REGION_WRITE);
    }
}
