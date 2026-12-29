package com.oz_coden.dust.fabric.mixin;

import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.oz_coden.dust.fabric.StructureBlend;
import java.util.List;
import net.minecraft.world.level.levelgen.Beardifier;
import net.minecraft.world.level.levelgen.densityfunction.DensityBuffer;
import net.minecraft.world.level.levelgen.densityfunction.DensityVolume;
import net.minecraft.world.level.levelgen.densityfunction.SamplerContext;
import net.minecraft.world.level.levelgen.structure.BoundingBox;
import net.minecraft.world.level.levelgen.structure.pools.JigsawJunction;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;

@Mixin(Beardifier.class)
abstract class BlendMixin {
    @Shadow @Final private List<Beardifier.Rigid> pieces;
    @Shadow @Final private List<JigsawJunction> junctions;
    @Shadow @Final private BoundingBox affectedBox;

    @WrapMethod(method = "sampleVolume")
    private void dust$blend(SamplerContext context, DensityBuffer out, DensityVolume volume, Operation<Void> original) {
        var session = StructureBlend.active();
        if (session == null || !session.fill((Beardifier) (Object) this, pieces, junctions, affectedBox,
                context, out, volume, original)) {
            original.call(context, out, volume);
        }
    }
}
