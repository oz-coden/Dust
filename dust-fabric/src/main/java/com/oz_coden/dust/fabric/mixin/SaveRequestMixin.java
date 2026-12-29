package com.oz_coden.dust.fabric.mixin;

import com.llamalad7.mixinextras.sugar.Share;
import com.llamalad7.mixinextras.sugar.ref.LocalRef;
import com.oz_coden.dust.fabric.ChunkProfile;
import com.oz_coden.dust.monitor.ChunkTimings.Mark;
import java.util.concurrent.CompletableFuture;
import net.minecraft.world.level.chunk.storage.SimpleRegionStorage;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(SimpleRegionStorage.class)
abstract class SaveRequestMixin {
    // The CompoundTag overload delegates here. Count a submission only once.
    private static final String DUST_WRITE_REQUEST = "write(Lnet/minecraft/world/level/ChunkPos;Ljava/util/function/Supplier;)"
            + "Ljava/util/concurrent/CompletableFuture;";

    @Inject(method = DUST_WRITE_REQUEST, at = @At("HEAD"))
    private void dust$submit(CallbackInfoReturnable<CompletableFuture<Void>> callback,
                             @Share("save") LocalRef<Mark> mark) {
        Mark start = ChunkProfile.begin();
        if (start != null && "chunk".equals(((SimpleRegionStorage) (Object) this).storageInfo().type())) {
            mark.set(start);
        }
    }

    @Inject(method = DUST_WRITE_REQUEST, at = @At("RETURN"))
    private void dust$observe(CallbackInfoReturnable<CompletableFuture<Void>> callback,
                              @Share("save") LocalRef<Mark> mark) {
        ChunkProfile.followWrite(mark.get(), callback.getReturnValue());
    }
}
