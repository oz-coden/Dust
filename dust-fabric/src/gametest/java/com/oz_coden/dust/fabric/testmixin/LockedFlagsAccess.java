package com.oz_coden.dust.fabric.testmixin;

import java.util.Map;
import net.minecraft.world.entity.ai.goal.Goal.Flag;
import net.minecraft.world.entity.ai.goal.GoalSelector;
import net.minecraft.world.entity.ai.goal.WrappedGoal;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

@Mixin(GoalSelector.class)
public interface LockedFlagsAccess {
    @Accessor("lockedFlags")
    Map<Flag, WrappedGoal> dust$locks();
}
