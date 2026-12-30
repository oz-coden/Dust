package com.oz_coden.dust.fabric.mixin;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import com.oz_coden.dust.fabric.SavePacing;
import it.unimi.dsi.fastutil.longs.LongSet;
import java.util.function.BooleanSupplier;
import net.minecraft.server.level.ChunkMap;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Constant;
import org.spongepowered.asm.mixin.injection.ModifyArg;
import org.spongepowered.asm.mixin.injection.ModifyConstant;

@Mixin(ChunkMap.class)
abstract class SavePacingMixin {
    @Shadow @Final private LongSet chunksToEagerlySave;
    @Unique private final SavePacing.Window dust$window = new SavePacing.Window();

    @ModifyArg(method = "tick(Ljava/util/function/BooleanSupplier;)V", allow = 1, index = 0,
            at = @At(value = "INVOKE", target = "Lnet/minecraft/server/level/ChunkMap;processUnloads(Ljava/util/function/BooleanSupplier;)V"))
    private BooleanSupplier dust$tag(BooleanSupplier budget) {
        return dust$window.tag(budget);
    }

    @ModifyConstant(method = "saveChunksEagerly", constant = @Constant(intValue = 20), allow = 1)
    private int dust$limit(int vanilla, BooleanSupplier budget) {
        if (!(budget instanceof SavePacing.Pass pass)) return vanilla;
        return pass.limit(dust$window, chunksToEagerlySave, vanilla);
    }

    @ModifyExpressionValue(method = "saveChunksEagerly", allow = 1, at = @At(value = "INVOKE",
            target = "Lnet/minecraft/server/level/ChunkMap;saveChunkIfNeeded(Lnet/minecraft/server/level/ChunkHolder;J)Z"))
    private boolean dust$saved(boolean saved, BooleanSupplier budget) {
        if (saved && budget instanceof SavePacing.Pass pass) pass.saved();
        return saved;
    }
}
