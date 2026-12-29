package com.oz_coden.dust.fabric.mixin;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import com.oz_coden.dust.fabric.EntityProfile;
import net.minecraft.world.entity.ai.attributes.AttributeInstance;
import org.objectweb.asm.Opcodes;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(AttributeInstance.class)
abstract class AttributeValueMixin {
    @ModifyExpressionValue(method = "getValue", allow = 1, at = @At(value = "FIELD", opcode = Opcodes.GETFIELD,
            target = "Lnet/minecraft/world/entity/ai/attributes/AttributeInstance;dirty:Z"))
    private boolean dust$value(boolean dirty) {
        EntityProfile.value(dirty);
        return dirty;
    }
}
