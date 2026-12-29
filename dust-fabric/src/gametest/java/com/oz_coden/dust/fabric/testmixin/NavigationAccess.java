package com.oz_coden.dust.fabric.testmixin;

import net.minecraft.world.entity.ai.navigation.PathNavigation;
import net.minecraft.world.level.pathfinder.Path;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

@Mixin(PathNavigation.class)
public interface NavigationAccess {
    @Accessor("path")
    void dust$path(Path path);

    @Accessor("hasDelayedRecomputation")
    void dust$delayed(boolean delayed);
}
