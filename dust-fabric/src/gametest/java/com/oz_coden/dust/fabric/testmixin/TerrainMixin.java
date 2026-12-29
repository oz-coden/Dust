package com.oz_coden.dust.fabric.testmixin;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import com.llamalad7.mixinextras.sugar.Local;
import java.util.LinkedHashMap;
import net.minecraft.core.registries.Registries;
import net.minecraft.gametest.framework.GameTestServer;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.WorldLoader;
import net.minecraft.world.level.dimension.LevelStem;
import net.minecraft.world.level.levelgen.NoiseBasedChunkGenerator;
import net.minecraft.world.level.levelgen.WorldDimensions;
import net.minecraft.world.level.levelgen.WorldOptions;
import net.minecraft.world.level.levelgen.presets.WorldPresets;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/** GameTestServer bakes its flat preset against an empty dimension registry. */
@Mixin(GameTestServer.class)
abstract class TerrainMixin {
    @ModifyExpressionValue(method = "lambda$create$1", at = @At(value = "FIELD",
            target = "Lnet/minecraft/gametest/framework/GameTestServer;WORLD_OPTIONS:"
                    + "Lnet/minecraft/world/level/levelgen/WorldOptions;"))
    private static WorldOptions dust$structures(WorldOptions options) {
        return Boolean.getBoolean("dust.compare.structures") ? options.withStructures(true) : options;
    }

    @ModifyExpressionValue(method = "lambda$create$1", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/world/level/levelgen/presets/WorldPreset;createWorldDimensions()"
                    + "Lnet/minecraft/world/level/levelgen/WorldDimensions;"))
    private static WorldDimensions dust$addTestLevels(WorldDimensions flat,
            @Local(argsOnly = true) WorldLoader.DataLoadContext context) {
        var dimensions = new LinkedHashMap<>(flat.dimensions());
        var normal = WorldPresets.getNormalOverworld(context.datapackWorldRegistries());
        var template = (NoiseBasedChunkGenerator) normal.generator();
        for (String name : new String[]{"terrain_a", "terrain_b", "terrain_c", "terrain_d"}) {
            var id = Identifier.fromNamespaceAndPath("oz_coden_dust_test", name);
            var generator = new NoiseBasedChunkGenerator(template.getBiomeSource(), template.generatorSettings());
            dimensions.put(ResourceKey.create(Registries.LEVEL_STEM, id), new LevelStem(normal.type(), generator));
        }
        return new WorldDimensions(dimensions);
    }
}
