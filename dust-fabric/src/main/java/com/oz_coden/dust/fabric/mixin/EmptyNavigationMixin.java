package com.oz_coden.dust.fabric.mixin;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import com.oz_coden.dust.server.FeatureTrial;
import java.util.Set;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Mob;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(ServerLevel.class)
abstract class EmptyNavigationMixin {
    @Shadow @Final private Set<Mob> navigatingMobs;
    @Shadow private volatile boolean isUpdatingNavigations;

    // At this point the chunk source and path type cache have already seen the
    // update. The only remaining work is to collect and notify navigations.
    @ModifyExpressionValue(method = "sendBlockUpdated", allow = 1, at = @At(value = "INVOKE",
            target = "Lnet/minecraft/world/phys/shapes/Shapes;joinIsNotEmpty("
                    + "Lnet/minecraft/world/phys/shapes/VoxelShape;Lnet/minecraft/world/phys/shapes/VoxelShape;"
                    + "Lnet/minecraft/world/phys/shapes/BooleanOp;)Z"))
    private boolean dust$changed(boolean changed) {
        if (!changed) return false;
        var session = FeatureTrial.NAVIGATION.active();
        if (session == null || isUpdatingNavigations || !((ServerLevel) (Object) this).getServer().isSameThread()) {
            return true;
        }
        boolean empty = navigatingMobs.isEmpty();
        session.record(empty ? 1 : 0);
        if (session.verifying()) {
            if (empty == navigatingMobs.iterator().hasNext()) session.mismatch();
            return true;
        }
        return !empty;
    }
}
