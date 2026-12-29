package com.oz_coden.dust.fabric.mixin;

import com.oz_coden.dust.fabric.WalkColumns;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.level.pathfinder.NodeEvaluator;
import net.minecraft.world.level.pathfinder.PathType;
import net.minecraft.world.level.pathfinder.PathfindingContext;
import net.minecraft.world.level.pathfinder.WalkNodeEvaluator;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;

@Mixin(WalkNodeEvaluator.class)
abstract class WalkMixin extends NodeEvaluator {
    // Intercept only the reducer inside the 26.4.1 cache miss handler. Hits run untouched.
    @Redirect(method = "lambda$getCachedPathType$0", allow = 1, at = @At(value = "INVOKE",
            target = "Lnet/minecraft/world/level/pathfinder/WalkNodeEvaluator;getPathTypeOfMob("
                    + "Lnet/minecraft/world/level/pathfinder/PathfindingContext;IIILnet/minecraft/world/entity/Mob;)"
                    + "Lnet/minecraft/world/level/pathfinder/PathType;"))
    private PathType dust$resolve(WalkNodeEvaluator evaluator, PathfindingContext context,
                                  int x, int y, int z, Mob mob) {
        if (evaluator.getClass() != WalkNodeEvaluator.class || entityWidth != 1 || entityDepth != 1
                || entityHeight < 1 || entityHeight > 2) {
            return evaluator.getPathTypeOfMob(context, x, y, z, mob);
        }
        return WalkColumns.resolve(evaluator, context, mob, x, y, z, entityHeight);
    }
}
