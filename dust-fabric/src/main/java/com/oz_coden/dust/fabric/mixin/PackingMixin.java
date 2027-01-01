package com.oz_coden.dust.fabric.mixin;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.llamalad7.mixinextras.sugar.Local;
import com.llamalad7.mixinextras.sugar.Share;
import com.llamalad7.mixinextras.sugar.ref.LocalRef;
import com.oz_coden.dust.minecraft.PaletteIndices;
import com.oz_coden.dust.server.FeatureTrial;
import com.oz_coden.dust.server.IndexBuffers;
import java.util.Arrays;
import net.minecraft.util.BitStorage;
import net.minecraft.world.level.chunk.HashMapPalette;
import net.minecraft.world.level.chunk.Palette;
import net.minecraft.world.level.chunk.PalettedContainer;
import net.minecraft.world.level.chunk.PalettedContainerRO;
import net.minecraft.world.level.chunk.Strategy;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(PalettedContainer.class)
abstract class PackingMixin<T> {
    @Unique private static final IndexBuffers dust$buffers = new IndexBuffers();

    @ModifyExpressionValue(method = "pack", allow = 1, at = @At(value = "INVOKE",
            target = "Lnet/minecraft/util/BitStorage;getBits()I"))
    private int dust$tableSize(int bits, @Local BitStorage storage, @Local Palette<T> source,
                               @Local(argsOnly = true) Strategy<T> strategy) {
        if (bits <= 12) return bits;
        var session = FeatureTrial.PACKING.active();
        if (session == null || session.verifying()) return bits;
        return PaletteIndices.tableBits(bits, storage, source, strategy);
    }

    @WrapOperation(method = "pack", allow = 1, at = @At(value = "INVOKE",
            target = "Lnet/minecraft/world/level/chunk/PalettedContainer;reencodeContents("
                    + "Lnet/minecraft/util/BitStorage;Lnet/minecraft/world/level/chunk/Palette;"
                    + "Lnet/minecraft/world/level/chunk/Palette;)[I"))
    private int[] dust$indices(BitStorage storage, Palette<T> source, Palette<T> target,
            Operation<int[]> original, @Local(argsOnly = true) Strategy<T> strategy,
            @Share("indices") LocalRef<int[]> scratch) {
        var session = FeatureTrial.PACKING.active();
        if (session == null || !PaletteIndices.supported(storage, source, target, strategy)) {
            return original.call(storage, source, target);
        }

        int[] buffer = dust$buffers.poll();
        session.record(buffer == null ? 0 : 1);
        if (buffer == null) buffer = new int[IndexBuffers.LENGTH];
        scratch.set(buffer);
        if (session.verifying()) {
            int[] vanilla = original.call(storage, source, target);
            int bits = PaletteIndices.tableBits(storage.getBits(), storage, source, strategy);
            var copy = new HashMapPalette<T>(bits);
            PaletteIndices.encode(buffer, storage, source, copy);
            if (!Arrays.equals(buffer, vanilla) || !PaletteIndices.samePalette(target, copy)) session.mismatch();
            return vanilla;
        }
        PaletteIndices.encode(buffer, storage, source, target);
        return buffer;
    }

    // Only pack consumes the indices synchronously into an independent long[]. On
    // exception the lease expires with this invocation, including during recursion.
    @Inject(method = "pack", at = @At("RETURN"), allow = 1)
    private void dust$recycle(CallbackInfoReturnable<PalettedContainerRO.PackedData<T>> result,
                              @Share("indices") LocalRef<int[]> scratch) {
        if (scratch.get() != null) dust$buffers.recycle(scratch.get());
    }
}
