package com.oz_coden.dust.fabric.testmixin;

import it.unimi.dsi.fastutil.longs.LongSet;
import java.util.function.BooleanSupplier;
import net.minecraft.server.level.ChunkMap;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;
import org.spongepowered.asm.mixin.gen.Invoker;

@Mixin(ChunkMap.class)
public interface EagerAccess {
    @Accessor("chunksToEagerlySave")
    LongSet dust$queue();

    @Invoker("tick")
    void dust$tick(BooleanSupplier time);
}
