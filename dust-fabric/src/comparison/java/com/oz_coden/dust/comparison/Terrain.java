package com.oz_coden.dust.comparison;

import java.nio.ByteBuffer;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.Arrays;
import java.util.HexFormat;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.Registries;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.level.chunk.LevelChunkSection;
import net.minecraft.world.level.chunk.status.ChunkStatus;
import net.minecraft.world.level.chunk.storage.SerializableChunkData;

/** Only the nine feature requests and the center FULL request are in the generation interval. */
final class Terrain {
    private Terrain() {}

    static LevelChunk generate(ServerLevel level, ChunkPos pos) {
        for (int dz = -1; dz <= 1; dz++) {
            for (int dx = -1; dx <= 1; dx++) {
                level.getChunk(pos.x() + dx, pos.z() + dz, ChunkStatus.FEATURES, true);
            }
        }
        return level.getChunk(pos.x(), pos.z());
    }

    // Hash decoded values in a fixed order. Palette indices and compressed bytes can vary.
    static String fingerprint(ServerLevel level, LevelChunk chunk) {
        if (chunk.getPersistedStatus() != ChunkStatus.FULL || chunk.getSections().length != 24) {
            throw new AssertionError("Incomplete chunk " + chunk.getPos());
        }
        try {
            var digest = MessageDigest.getInstance("SHA-256");
            var biomes = level.registryAccess().lookupOrThrow(Registries.BIOME);
            var data = ByteBuffer.allocate(4096 * 8);
            for (var section : chunk.getSections()) {
                data.clear();
                for (int i = 0; i < 4096; i++) {
                    int x = i & 15, y = i >> 8, z = (i >> 4) & 15;
                    data.putInt(Block.getId(section.getBlockState(x, y, z)));
                    data.putInt(biomes.getId(section.getBiome(x, y, z).value()));
                }
                digest.update(data.array());
            }
            chunk.getHeightmaps().stream().sorted(java.util.Map.Entry.comparingByKey()).forEach(entry -> {
                data.clear().putInt(entry.getKey().ordinal());
                for (long word : entry.getValue().getRawData()) data.putLong(word);
                digest.update(data.flip());
            });
            return HexFormat.of().formatHex(digest.digest());
        } catch (NoSuchAlgorithmException ex) {
            throw new AssertionError(ex);
        }
    }

    static BlockPos marker(LevelChunk chunk) {
        var pos = chunk.getPos();
        return new BlockPos(pos.x() * 16 + 5, chunk.getMinY() + 20, pos.z() * 16 + 6);
    }

    static void mark(LevelChunk chunk) {
        var marker = marker(chunk);
        if (chunk.getBlockState(marker).is(Blocks.GOLD_BLOCK)) throw new AssertionError("Unexpected marker");
        chunk.setBlockState(marker, Blocks.GOLD_BLOCK.defaultBlockState(), 0);
        chunk.markUnsaved();
    }

    static void checkSaved(ServerLevel level, LevelChunk chunk) {
        var pos = chunk.getPos();
        var tag = level.getChunkSource().chunkMap.read(pos).join().orElseThrow();
        var saved = SerializableChunkData.parse(level, level.palettedContainerFactory(), tag);
        if (saved == null || !saved.chunkPos().equals(pos) || saved.chunkStatus() != ChunkStatus.FULL) {
            throw new AssertionError("Missing saved FULL chunk " + pos);
        }
        for (var entry : chunk.getHeightmaps()) {
            if (entry.getKey().keepAfterWorldgen()
                    && !Arrays.equals(entry.getValue().getRawData(), saved.heightmaps().get(entry.getKey()))) {
                throw new AssertionError("Heightmap changed after flush " + entry.getKey());
            }
        }
        var sections = chunk.getSections();
        int checked = 0;
        for (var data : saved.sectionData()) {
            if (data.chunkSection() == null) continue;
            int index = data.y() - level.getMinSectionY();
            int bit = 1 << index;
            if (index < 0 || index >= sections.length || (checked & bit) != 0) {
                throw new AssertionError("Unexpected section " + data.y());
            }
            checked |= bit;
            compare(sections[index], data.chunkSection(), pos, index);
        }
        if (checked != (1 << sections.length) - 1 || !chunk.getBlockState(marker(chunk)).is(Blocks.GOLD_BLOCK)) {
            throw new AssertionError("Missing section or marker at " + pos);
        }
    }

    private static void compare(LevelChunkSection a, LevelChunkSection b, ChunkPos pos, int index) {
        for (int i = 0; i < 4096; i++) {
            int x = i & 15, y = i >> 8, z = (i >> 4) & 15;
            if (a.getBlockState(x, y, z) != b.getBlockState(x, y, z)
                    || a.getBiome(x, y, z).value() != b.getBiome(x, y, z).value()) {
                throw new AssertionError("Readback mismatch at " + pos + " section " + index + " index " + i);
            }
        }
    }
}
