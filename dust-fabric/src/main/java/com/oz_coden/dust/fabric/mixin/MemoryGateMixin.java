package com.oz_coden.dust.fabric.mixin;

import com.google.common.collect.ImmutableMap;
import com.oz_coden.dust.fabric.ServerOptions;
import java.util.Map;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.Brain;
import net.minecraft.world.entity.ai.behavior.Behavior;
import net.minecraft.world.entity.ai.memory.MemoryModuleType;
import net.minecraft.world.entity.ai.memory.MemoryStatus;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Keep one failing prerequisite. Recheck it against the current brain, including after expiry. */
@Mixin(Behavior.class)
abstract class MemoryGateMixin {
    @Shadow @Final protected Map<MemoryModuleType<?>, MemoryStatus> entryCondition;
    @Unique private MemoryModuleType<?> dust$failed;

    @Inject(method = "hasRequiredMemories", at = @At("HEAD"), cancellable = true)
    private void dust$gate(LivingEntity entity, CallbackInfoReturnable<Boolean> cir) {
        if (!ServerOptions.get().experiments().memories() || entryCondition.size() < 2
                || !(entryCondition instanceof ImmutableMap)) return;
        var brain = entity.getBrain();
        if (brain.getClass() != Brain.class) return;
        if (dust$failed != null && !brain.checkMemory(dust$failed, entryCondition.get(dust$failed))) {
            cir.setReturnValue(false);
            return;
        }
        dust$failed = null;
        for (var condition : entryCondition.entrySet()) {
            if (!brain.checkMemory(condition.getKey(), condition.getValue())) {
                dust$failed = condition.getKey();
                cir.setReturnValue(false);
                return;
            }
        }
        cir.setReturnValue(true);
    }
}
