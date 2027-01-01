package com.oz_coden.dust.fabric.mixin;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.llamalad7.mixinextras.sugar.Share;
import com.llamalad7.mixinextras.sugar.ref.LocalRef;
import com.oz_coden.dust.server.FeatureTrial;
import com.oz_coden.dust.server.TargetCursor;
import java.util.Iterator;
import java.util.List;
import net.minecraft.world.level.levelgen.feature.BlockReplacement;
import net.minecraft.world.level.levelgen.feature.OreFeature;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(OreFeature.class)
abstract class OreTargetsMixin {
    // In 26.4.1 this iterator is consumed entirely inside one candidate's loop.
    // Each invocation (including a nested placement) has its own stack-local cursor.
    @WrapOperation(method = "doPlace", allow = 1, at = @At(value = "INVOKE",
            target = "Ljava/util/List;iterator()Ljava/util/Iterator;"))
    private Iterator<BlockReplacement> dust$targets(List<BlockReplacement> targets,
            Operation<Iterator<BlockReplacement>> original,
            @Share("targets") LocalRef<TargetCursor<BlockReplacement>> local) {
        var session = FeatureTrial.ORES.active();
        if (session == null) return original.call(targets);
        var cursor = local.get();
        boolean reuse = cursor != null && cursor.matches(targets);
        if (!reuse) {
            cursor = TargetCursor.create(targets);
            if (cursor == null) {
                session.fallback();
                return original.call(targets);
            }
            local.set(cursor);
        }
        session.record(reuse ? 1 : 0);
        if (session.verifying()) {
            if (!cursor.sameOrder(targets.iterator())) session.mismatch();
            return original.call(targets);
        }
        return cursor.rewind();
    }
}
