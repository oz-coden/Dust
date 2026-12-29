package com.ozcoden.dust.fabric.mixin;

import com.llamalad7.mixinextras.sugar.Local;
import com.ozcoden.dust.fabric.MobTrial;
import com.ozcoden.dust.fabric.WalkColumns;
import it.unimi.dsi.fastutil.longs.Long2ObjectFunction;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.pathfinder.NodeEvaluator;
import net.minecraft.world.level.pathfinder.PathType;
import net.minecraft.world.level.pathfinder.WalkNodeEvaluator;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyArg;

@Mixin(WalkNodeEvaluator.class)
abstract class WalkMixin extends NodeEvaluator {
    @Unique private Long2ObjectFunction<PathType> dust$column;

    // Replace only the function used on a miss. Keep the original map, lifetime and key.
    @ModifyArg(method = "getCachedPathType", index = 1, allow = 1, at = @At(value = "INVOKE",
            target = "Lit/unimi/dsi/fastutil/longs/Long2ObjectMap;computeIfAbsent(JLit/unimi/dsi/fastutil/longs/Long2ObjectFunction;)Ljava/lang/Object;"))
    private Long2ObjectFunction<PathType> dust$miss(long key, Long2ObjectFunction<PathType> original,
            @Local(argsOnly = true, ordinal = 0) int x, @Local(argsOnly = true, ordinal = 1) int y,
            @Local(argsOnly = true, ordinal = 2) int z) {
        if (MobTrial.WALK.active() == null || !WalkNodeEvaluator.class.equals(getClass())
                || entityWidth != 1 || entityDepth != 1 || entityHeight < 1 || entityHeight > 2
                || BlockPos.getX(key) != x || BlockPos.getY(key) != y || BlockPos.getZ(key) != z) {
            return original;
        }
        if (dust$column == null) dust$column = this::dust$resolve;
        return dust$column;
    }

    @Unique private PathType dust$resolve(long key) {
        return WalkColumns.resolve((WalkNodeEvaluator) (Object) this, currentContext, mob,
                BlockPos.getX(key), BlockPos.getY(key), BlockPos.getZ(key), entityHeight);
    }
}
