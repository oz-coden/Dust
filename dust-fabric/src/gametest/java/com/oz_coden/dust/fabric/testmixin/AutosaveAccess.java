package com.oz_coden.dust.fabric.testmixin;

import net.minecraft.server.MinecraftServer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Invoker;

@Mixin(MinecraftServer.class)
public interface AutosaveAccess {
    @Invoker("autoSave")
    void dust$autosave();
}
