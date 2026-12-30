package com.oz_coden.dust.fabric.mixin;

import com.oz_coden.dust.fabric.ServerOptions;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.tags.BlockTags;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.CropBlock;
import net.minecraft.world.level.block.FarmlandBlock;
import net.minecraft.world.level.chunk.LevelChunk;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(CropBlock.class)
abstract class CropMixin {
    // Read only the current chunk, never hold a block or chunk reference between random ticks.
    @Inject(method = "getGrowthSpeed", at = @At("HEAD"), cancellable = true, allow = 1)
    private static void dust$growth(Block block, BlockGetter world, BlockPos pos, CallbackInfoReturnable<Float> cir) {
        if (!ServerOptions.get().crops() || world.getClass() != ServerLevel.class) return;
        int x = pos.getX(), y = pos.getY(), z = pos.getZ();
        if ((x & 15) == 0 || (x & 15) == 15 || (z & 15) == 0 || (z & 15) == 15) return;
        ServerLevel level = (ServerLevel) world;
        if (!level.getServer().isSameThread()) return;
        LevelChunk chunk = level.getChunkSource().getChunkNow(x >> 4, z >> 4);
        if (chunk == null || chunk.getClass() != LevelChunk.class) return;
        var cursor = new BlockPos.MutableBlockPos();
        int quarters = 4;
        for (int dx = -1; dx <= 1; dx++) {
            for (int dz = -1; dz <= 1; dz++) {
                var soil = chunk.getBlockState(cursor.set(x + dx, y - 1, z + dz));
                if (!soil.is(BlockTags.GROWS_CROPS)) continue;
                int weight = soil.getValueOrElse(FarmlandBlock.MOISTURE, 0) > 0 ? 3 : 1;
                quarters += dx == 0 && dz == 0 ? 4 * weight : weight;
            }
        }
        boolean row = chunk.getBlockState(cursor.set(x - 1, y, z)).is(block)
                || chunk.getBlockState(cursor.set(x + 1, y, z)).is(block);
        boolean column = chunk.getBlockState(cursor.set(x, y, z - 1)).is(block)
                || chunk.getBlockState(cursor.set(x, y, z + 1)).is(block);
        boolean crowded = (row && column)
                || chunk.getBlockState(cursor.set(x - 1, y, z - 1)).is(block)
                || chunk.getBlockState(cursor.set(x + 1, y, z - 1)).is(block)
                || chunk.getBlockState(cursor.set(x + 1, y, z + 1)).is(block)
                || chunk.getBlockState(cursor.set(x - 1, y, z + 1)).is(block);
        cir.setReturnValue(quarters * (crowded ? 0.125f : 0.25f));
    }
}
