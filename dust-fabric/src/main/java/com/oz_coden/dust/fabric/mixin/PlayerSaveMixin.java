package com.oz_coden.dust.fabric.mixin;

import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.oz_coden.dust.fabric.ChunkProfile;
import com.oz_coden.dust.monitor.ChunkTimings.Stage;
import net.minecraft.server.PlayerAdvancements;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.players.PlayerList;
import net.minecraft.stats.ServerStatsCounter;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.storage.PlayerDataStorage;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(PlayerList.class)
abstract class PlayerSaveMixin {
    @WrapMethod(method = "saveAll")
    private void dust$players(Operation<Void> original) {
        var mark = ChunkProfile.begin();
        original.call();
        ChunkProfile.finish(mark, Stage.SAVE_PLAYERS);
    }

    @WrapMethod(method = "save")
    private void dust$player(ServerPlayer player, Operation<Void> original) {
        var mark = ChunkProfile.begin();
        original.call(player);
        ChunkProfile.finish(mark, Stage.SAVE_PLAYER);
    }

    @WrapOperation(method = "save", allow = 1, at = @At(value = "INVOKE",
            target = "Lnet/minecraft/world/level/storage/PlayerDataStorage;save(Lnet/minecraft/world/entity/player/Player;)V"))
    private void dust$data(PlayerDataStorage storage, Player player, Operation<Void> original) {
        var mark = ChunkProfile.begin();
        original.call(storage, player);
        ChunkProfile.finish(mark, Stage.PLAYER_DATA);
    }

    @WrapOperation(method = "save", allow = 1, at = @At(value = "INVOKE",
            target = "Lnet/minecraft/stats/ServerStatsCounter;save()V"))
    private void dust$stats(ServerStatsCounter storage, Operation<Void> original) {
        var mark = ChunkProfile.begin();
        original.call(storage);
        ChunkProfile.finish(mark, Stage.PLAYER_STATS);
    }

    @WrapOperation(method = "save", allow = 1, at = @At(value = "INVOKE",
            target = "Lnet/minecraft/server/PlayerAdvancements;save()V"))
    private void dust$advancements(PlayerAdvancements storage, Operation<Void> original) {
        var mark = ChunkProfile.begin();
        original.call(storage);
        ChunkProfile.finish(mark, Stage.PLAYER_ADVANCEMENTS);
    }
}
