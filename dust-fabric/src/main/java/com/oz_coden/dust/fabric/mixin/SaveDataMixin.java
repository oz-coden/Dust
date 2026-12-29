package com.oz_coden.dust.fabric.mixin;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.llamalad7.mixinextras.sugar.Share;
import com.llamalad7.mixinextras.sugar.ref.LocalRef;
import com.mojang.serialization.Codec;
import com.oz_coden.dust.fabric.ChunkProfile;
import com.oz_coden.dust.fabric.SavePalettes;
import com.oz_coden.dust.monitor.ChunkTimings.Mark;
import com.oz_coden.dust.monitor.ChunkTimings.Stage;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.level.chunk.storage.SerializableChunkData;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.Slice;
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
    private void dust$beforeTag(CallbackInfoReturnable<CompoundTag> callback,
                                @Share("tag") LocalRef<Mark> mark,
                                @Share("palettes") LocalRef<SavePalettes> palettes) {
        mark.set(ChunkProfile.begin());
        palettes.set(SavePalettes.begin(((SerializableChunkData) (Object) this).chunkStatus()));
    }

    @WrapOperation(method = "write", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/nbt/CompoundTag;store(Ljava/lang/String;Lcom/mojang/serialization/Codec;"
                    + "Ljava/lang/Object;)V"), require = 2, allow = 2,
            slice = @Slice(
                    from = @At(value = "INVOKE", target = "Lnet/minecraft/world/level/chunk/LevelChunkSection;"
                            + "getStates()Lnet/minecraft/world/level/chunk/PalettedContainer;"),
                    to = @At(value = "INVOKE", target = "Lnet/minecraft/world/level/biome/NoiseBiomeChunk;"
                            + "getSection(I)Lnet/minecraft/world/level/chunk/PalettedContainerRO;")))
    private void dust$encode(CompoundTag target, String key, Codec<?> codec, Object input, Operation<Void> original,
                             @Share("palettes") LocalRef<SavePalettes> palettes) {
        var scope = palettes.get();
        if (scope == null) original.call(target, key, codec, input);
        else scope.store(target, key, codec, input, original);
    }

    @Inject(method = "write", at = @At("RETURN"))
    private void dust$afterTag(CallbackInfoReturnable<CompoundTag> callback, @Share("tag") LocalRef<Mark> mark) {
        ChunkProfile.finish(mark.get(), Stage.SAVE_TAG);
    }
}
