package com.oz_coden.dust.fabric.mixin;

import com.oz_coden.dust.fabric.BlockContacts;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.BlockGetter.BlockStepVisitor;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;

@Mixin(Entity.class)
abstract class BlockContactsMixin {
    @Redirect(method = "checkInsideBlocks(Lnet/minecraft/world/phys/Vec3;Lnet/minecraft/world/phys/Vec3;"
            + "Lnet/minecraft/world/entity/InsideBlockEffectApplier$StepBasedCollector;"
            + "Lit/unimi/dsi/fastutil/longs/LongSet;I)I", allow = 1, at = @At(value = "INVOKE",
            target = "Lnet/minecraft/world/level/BlockGetter;forEachBlockIntersectedBetween("
                    + "Lnet/minecraft/world/phys/Vec3;Lnet/minecraft/world/phys/Vec3;"
                    + "Lnet/minecraft/world/phys/AABB;Lnet/minecraft/world/level/BlockGetter$BlockStepVisitor;)Z"))
    private boolean dust$contacts(Vec3 from, Vec3 to, AABB box, BlockStepVisitor visitor) {
        return BlockContacts.visit(from, to, box, visitor);
    }
}
