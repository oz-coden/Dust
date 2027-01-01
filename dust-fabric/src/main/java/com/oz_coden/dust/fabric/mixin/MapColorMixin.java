package com.oz_coden.dust.fabric.mixin;

import com.oz_coden.dust.server.MapCadence;
import net.minecraft.world.level.saveddata.maps.MapItemSavedData;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(MapItemSavedData.class)
abstract class MapColorMixin implements MapCadence.Colors {
    @Unique private MapCadence.Revision dust$revision;

    @Override public MapCadence.Revision dust$colors() {
        if (dust$revision == null) dust$revision = new MapCadence.Revision();
        return dust$revision;
    }

    @Inject(method = "setColorsDirty", at = @At("HEAD"))
    private void dust$changed(CallbackInfo ci) {
        if (dust$revision != null) dust$revision.changed();
    }
}
