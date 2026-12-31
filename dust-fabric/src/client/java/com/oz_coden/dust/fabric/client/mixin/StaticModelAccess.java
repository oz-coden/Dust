package com.oz_coden.dust.fabric.client.mixin;

import java.util.List;
import net.minecraft.client.resources.model.geometry.ItemQuads;
import net.minecraft.client.color.item.ItemTintSource;
import net.minecraft.client.renderer.item.CuboidItemModelWrapper;
import net.minecraft.client.renderer.item.ModelRenderProperties;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

@Mixin(CuboidItemModelWrapper.class)
public interface StaticModelAccess {
    @Accessor("tints") List<ItemTintSource> dust$tints();
    @Accessor("itemQuads") ItemQuads dust$quads();
    @Accessor("properties") ModelRenderProperties dust$properties();
    @Accessor("animated") boolean dust$animated();
}
