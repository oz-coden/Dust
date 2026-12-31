package com.oz_coden.dust.fabric.mixin;

import com.oz_coden.dust.fabric.Livestock;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.ai.navigation.PathNavigation;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.Constant;
import org.spongepowered.asm.mixin.injection.ModifyConstant;

@Mixin(PathNavigation.class)
abstract class RepathMixin {
    @Shadow @Final protected Mob mob;

    // Preserve delayed recomputation and the first path request.
    @ModifyConstant(method = "recomputePath", constant = @Constant(longValue = 20L), allow = 1)
    private long dust$repath(long normal) { return Livestock.repath(mob, normal); }
}
