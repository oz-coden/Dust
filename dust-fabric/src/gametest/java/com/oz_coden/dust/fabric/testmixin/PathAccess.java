package com.oz_coden.dust.fabric.testmixin;

import net.minecraft.core.BlockPos;
import net.minecraft.world.level.pathfinder.Node;
import net.minecraft.world.level.pathfinder.Path;
import net.minecraft.world.level.pathfinder.PathFinder;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Invoker;

@Mixin(PathFinder.class)
public interface PathAccess {
    @Invoker("reconstructPath")
    Path dust$invokePath(Node end, BlockPos target, boolean reached);
}
