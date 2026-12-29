package com.oz_coden.dust.fabric.mixin;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import com.oz_coden.dust.fabric.EntityProfile;
import java.util.Set;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Mob;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(ServerLevel.class)
abstract class NavigationScanMixin {
    @ModifyExpressionValue(method = "sendBlockUpdated", allow = 1, at = @At(value = "FIELD",
            target = "Lnet/minecraft/server/level/ServerLevel;navigatingMobs:Ljava/util/Set;"))
    private Set<Mob> dust$scan(Set<Mob> mobs) {
        EntityProfile.scan();
        return mobs;
    }

    @ModifyExpressionValue(method = "sendBlockUpdated", allow = 1, at = @At(value = "INVOKE",
            target = "Lnet/minecraft/world/entity/ai/navigation/PathNavigation;shouldRecomputePath(Lnet/minecraft/core/BlockPos;)Z"))
    private boolean dust$check(boolean match) {
        EntityProfile.checked(match);
        return match;
    }
}
