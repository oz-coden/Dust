package com.oz_coden.dust.fabric.mixin;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.oz_coden.dust.fabric.ServerOptions;
import com.oz_coden.dust.server.MapCadence;
import net.minecraft.server.level.ServerEntity;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.decoration.GlowItemFrame;
import net.minecraft.world.entity.decoration.ItemFrame;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.saveddata.maps.MapId;
import net.minecraft.world.level.saveddata.maps.MapItemSavedData;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(ServerEntity.class)
abstract class MapUpdateMixin {
    @Shadow @Final private Entity entity;
    @Unique private MapCadence dust$maps;

    // Null skips only the player loop. Vanilla still synchronizes the frame and its metadata.
    @WrapOperation(method = "sendChanges", allow = 1, at = @At(value = "INVOKE",
            target = "Lnet/minecraft/world/item/MapItem;getSavedData("
                    + "Lnet/minecraft/world/level/saveddata/maps/MapId;Lnet/minecraft/world/level/Level;)"
                    + "Lnet/minecraft/world/level/saveddata/maps/MapItemSavedData;"))
    private MapItemSavedData dust$map(MapId id, Level level, Operation<MapItemSavedData> original) {
        int every = ServerOptions.get().mapEvery();
        if (every == 1 || id == null || (entity.getClass() != ItemFrame.class
                && entity.getClass() != GlowItemFrame.class)) {
            dust$maps = null;
        } else {
            if (dust$maps == null) dust$maps = new MapCadence();
            if (ServerOptions.get().experiments().mapWake()) {
                var data = original.call(id, level);
                if (!(data instanceof MapCadence.Colors colors)) {
                    dust$maps = null;
                    return data;
                }
                return dust$maps.due(id.id(), every, entity.getId(), colors.dust$colors()) ? data : null;
            }
            if (!dust$maps.due(id.id(), every, entity.getId())) return null;
        }
        return original.call(id, level);
    }
}
