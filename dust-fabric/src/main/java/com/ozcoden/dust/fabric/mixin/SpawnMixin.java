package com.ozcoden.dust.fabric.mixin;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.llamalad7.mixinextras.sugar.Local;
import com.llamalad7.mixinextras.sugar.Share;
import com.llamalad7.mixinextras.sugar.ref.LocalRef;
import com.ozcoden.dust.fabric.MobTrial;
import com.ozcoden.dust.fabric.SpawnBatch;
import it.unimi.dsi.fastutil.objects.ObjectArrayList;
import java.util.List;
import net.minecraft.server.level.ChunkMap;
import net.minecraft.server.level.PlayerMap;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.chunk.LevelChunk;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(ChunkMap.class)
abstract class SpawnMixin {
    @Shadow @Final private PlayerMap playerMap;
    @Shadow @Final private ServerLevel level;

    @Shadow private boolean playerIsCloseEnoughForSpawning(ServerPlayer player, ChunkPos pos) {
        throw new AssertionError();
    }

    @WrapOperation(method = "collectSpawningChunks", allow = 1, at = @At(value = "INVOKE",
            target = "Lnet/minecraft/server/level/ChunkMap;anyPlayerCloseEnoughForSpawningInternal(Lnet/minecraft/world/level/ChunkPos;)Z"))
    private boolean dust$near(ChunkMap map, ChunkPos pos, Operation<Boolean> original,
                              @Share("dustBatch") LocalRef<SpawnBatch> ref, @Local(argsOnly = true) List<LevelChunk> out) {
        var session = MobTrial.SPAWNING.active();
        if (session == null) return original.call(map, pos);
        var batch = ref.get();
        if (batch == null && out.getClass() == ObjectArrayList.class && level.getServer().isSameThread()) {
            batch = SpawnBatch.capture(session, playerMap.getAllPlayers());
            ref.set(batch);
        }
        if (batch == null || !batch.accepts(session, playerMap.getAllPlayers().size())) {
            session.fallback();
            return original.call(map, pos);
        }

        // Minecraft still evaluates current position and spectator status for each candidate chunk.
        boolean close = false;
        for (var player : batch.nextCheck()) {
            if (playerIsCloseEnoughForSpawning(player, pos)) {
                close = true;
                break;
            }
        }
        if (!session.verifying()) return close;
        boolean reference = original.call(map, pos);
        if (close != reference) session.mismatch();
        return reference;
    }

    @Inject(method = "collectSpawningChunks", at = @At("RETURN"))
    private void dust$done(CallbackInfo ci, @Share("dustBatch") LocalRef<SpawnBatch> ref) {
        if (ref.get() != null) ref.get().finish();
    }
}
