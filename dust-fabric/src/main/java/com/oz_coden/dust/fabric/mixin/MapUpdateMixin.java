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
        var policy = ServerOptions.get();
        int every = policy.mapEvery();
        if (every == 1 || id == null || (entity.getClass() != ItemFrame.class
                && entity.getClass() != GlowItemFrame.class)) {
            dust$maps = null;
        } else {
            if (dust$maps == null) dust$maps = new MapCadence();
            if (policy.experiments().mapWake()) {
                boolean auto = policy.experiments().mapAuto();
                if (auto && dust$maps.normal(id.id(), every, entity.getId())) return original.call(id, level);
                var data = original.call(id, level);
                if (!(data instanceof MapCadence.Colors colors)) {
                    dust$maps = null;
                    return data;
                }
                boolean due = auto ? dust$maps.adaptive(id.id(), every, entity.getId(), colors.dust$colors())
                        : dust$maps.due(id.id(), every, entity.getId(), colors.dust$colors());
                return due ? data : null;
            }
            if (!dust$maps.due(id.id(), every, entity.getId())) return null;
        }
        return original.call(id, level);
    }
}
