package com.oz_coden.dust.minecraft;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.tags.BlockTags;
import net.minecraft.world.level.block.LeavesBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.level.chunk.LevelChunkSection;

/** Resolve a single vanilla neighbour stencil without loading chunks or retaining a palette. */
public final class LeafDistance {
    private static final Direction[] FACES = Direction.values();

    private LeafDistance() {}

    /** A null result delegates the entire query, including all cross-section reads, to the game. */
    public static BlockState resolve(BlockState state, ServerLevel level, BlockPos pos) {
        int x = pos.getX() & 15, y = pos.getY() & 15, z = pos.getZ() & 15;
        if (x == 0 || x == 15 || y == 0 || y == 15 || z == 0 || z == 15
                || level.getClass() != ServerLevel.class || !level.getServer().isSameThread()
                || level.isOutsideBuildHeight(pos.getY())) return null;
        var chunk = level.getChunkSource().getChunkNow(pos.getX() >> 4, pos.getZ() >> 4);
        if (chunk == null || chunk.getClass() != LevelChunk.class) return null;
        var section = chunk.getSection(chunk.getSectionIndex(pos.getY()));
        if (section.getClass() != LevelChunkSection.class || section.hasOnlyAir()) return null;
        int distance = LeavesBlock.DECAY_DISTANCE;
        for (var face : FACES) {
            var neighbour = section.getBlockState(x + face.getStepX(), y + face.getStepY(), z + face.getStepZ());
            // Keep the game's data-pack tag, custom distance property and short-circuit order.
            int next = neighbour.is(BlockTags.PREVENTS_NEARBY_LEAF_DECAY) ? 1
                    : neighbour.getValueOrElse(LeavesBlock.DISTANCE, LeavesBlock.DECAY_DISTANCE) + 1;
            if (next < distance) distance = next;
            if (distance == 1) break;
        }
        return state.setValue(LeavesBlock.DISTANCE, distance);
    }
}
