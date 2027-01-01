package com.oz_coden.dust.fabric.mixin;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import com.oz_coden.dust.fabric.GoalLocks;
import com.oz_coden.dust.server.FeatureTrial;
import java.util.EnumMap;
import java.util.Map;
import java.util.Set;
import net.minecraft.world.entity.ai.goal.Goal.Flag;
import net.minecraft.world.entity.ai.goal.GoalSelector;
import net.minecraft.world.entity.ai.goal.WrappedGoal;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(GoalSelector.class)
abstract class GoalLocksMixin {
    @Shadow @Final private Map<Flag, WrappedGoal> lockedFlags;
    @Unique private GoalLocks dust$view;

    @ModifyExpressionValue(method = "tick", allow = 1, at = @At(value = "INVOKE",
            target = "Ljava/util/Map;entrySet()Ljava/util/Set;"))
    private Set<Map.Entry<Flag, WrappedGoal>> dust$flags(Set<Map.Entry<Flag, WrappedGoal>> entries) {
        var session = FeatureTrial.GOALS.active();
        if (session == null) return entries;
        if (lockedFlags.getClass() != EnumMap.class || entries != lockedFlags.entrySet()) {
            session.fallback();
            return entries;
        }
        // Vanilla only invokes removeIf here. EmptySet avoids the EnumMap iterator.
        if (entries.isEmpty()) return java.util.Collections.emptySet();
        if (dust$view == null || !dust$view.wraps(lockedFlags, entries)) {
            dust$view = new GoalLocks(lockedFlags, entries);
        }
        return dust$view;
    }
}
