package com.oz_coden.dust.fabric.mixin;

import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.oz_coden.dust.fabric.MobPaths;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.pathfinder.Node;
import net.minecraft.world.level.pathfinder.Path;
import net.minecraft.world.level.pathfinder.PathFinder;
import org.spongepowered.asm.mixin.Mixin;

@Mixin(PathFinder.class)
abstract class PathMixin {
    @WrapMethod(method = "reconstructPath")
    private Path dust$path(Node end, BlockPos target, boolean reached, Operation<Path> original) {
        return MobPaths.assemble(end, target, reached, original);
    }
}
