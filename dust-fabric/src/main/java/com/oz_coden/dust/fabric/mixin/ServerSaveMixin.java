package com.oz_coden.dust.fabric.mixin;

import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.oz_coden.dust.fabric.ChunkProfile;
import com.oz_coden.dust.monitor.ChunkTimings.Stage;
import net.minecraft.server.MinecraftServer;
import org.spongepowered.asm.mixin.Mixin;

@Mixin(MinecraftServer.class)
abstract class ServerSaveMixin {
    @WrapMethod(method = "autoSave")
    private void dust$autosave(Operation<Void> original) {
        boolean once = ChunkProfile.beginAutosave();
        try {
            var mark = ChunkProfile.begin();
            original.call();
            ChunkProfile.finish(mark, Stage.AUTOSAVE);
        } finally {
            if (once) ChunkProfile.endAutosave();
        }
    }

    @WrapMethod(method = "saveEverything")
    private boolean dust$everything(boolean quiet, boolean flush, boolean force, Operation<Boolean> original) {
        var mark = ChunkProfile.begin();
        boolean result = original.call(quiet, flush, force);
        ChunkProfile.finish(mark, Stage.SAVE_EVERYTHING);
        return result;
    }

    @WrapMethod(method = "saveAllChunks")
    private boolean dust$worlds(boolean quiet, boolean flush, boolean force, Operation<Boolean> original) {
        var mark = ChunkProfile.begin();
        boolean result = original.call(quiet, flush, force);
        ChunkProfile.finish(mark, Stage.SAVE_WORLDS);
        return result;
    }
}
