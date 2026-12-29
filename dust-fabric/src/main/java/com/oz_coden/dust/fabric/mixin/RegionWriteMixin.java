package com.oz_coden.dust.fabric.mixin;

import com.oz_coden.dust.fabric.ChunkObserver;
import java.nio.ByteBuffer;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.chunk.storage.RegionFile;
import net.minecraft.world.level.chunk.storage.RegionStorageInfo;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(RegionFile.class)
abstract class RegionWriteMixin {
    @Shadow @Final private RegionStorageInfo info;

    @Inject(method = "write", at = @At("RETURN"))
    private void dust$written(ChunkPos pos, ByteBuffer record, CallbackInfo callback) {
        // ChunkBuffer wraps [0, count). FileChannel.write advances position, leaving limit intact.
        ChunkObserver.regionWritten(info, record.limit());
    }
}
