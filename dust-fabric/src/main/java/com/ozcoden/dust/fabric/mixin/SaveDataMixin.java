package com.ozcoden.dust.fabric.mixin;

import com.llamalad7.mixinextras.sugar.Share;
import com.llamalad7.mixinextras.sugar.ref.LocalRef;
import com.ozcoden.dust.fabric.ChunkProfile;
import com.ozcoden.dust.monitor.ChunkTimings.Mark;
import com.ozcoden.dust.monitor.ChunkTimings.Stage;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.level.chunk.storage.SerializableChunkData;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(SerializableChunkData.class)
abstract class SaveDataMixin {
    @Inject(method = "copyOf", at = @At("HEAD"))
    private static void dust$beforeCopy(CallbackInfoReturnable<SerializableChunkData> callback,
                                        @Share("copy") LocalRef<Mark> mark) {
        mark.set(ChunkProfile.begin());
    }

    @Inject(method = "copyOf", at = @At("RETURN"))
    private static void dust$afterCopy(CallbackInfoReturnable<SerializableChunkData> callback,
                                       @Share("copy") LocalRef<Mark> mark) {
        ChunkProfile.finish(mark.get(), Stage.SAVE_COPY);
    }

    @Inject(method = "write", at = @At("HEAD"))
    private void dust$beforeTag(CallbackInfoReturnable<CompoundTag> callback, @Share("tag") LocalRef<Mark> mark) {
        mark.set(ChunkProfile.begin());
    }

    @Inject(method = "write", at = @At("RETURN"))
    private void dust$afterTag(CallbackInfoReturnable<CompoundTag> callback, @Share("tag") LocalRef<Mark> mark) {
        ChunkProfile.finish(mark.get(), Stage.SAVE_TAG);
    }
}
