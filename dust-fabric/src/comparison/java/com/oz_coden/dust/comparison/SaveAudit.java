package com.oz_coden.dust.comparison;

import java.io.DataOutputStream;
import java.io.IOException;
import java.io.OutputStream;
import java.security.DigestOutputStream;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.HashMap;
import java.util.HexFormat;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.LongTag;
import net.minecraft.nbt.Tag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.block.Blocks;

/** A cold reader can inspect every saved neighbor before requesting any live chunks. */
final class SaveAudit {
    private SaveAudit() {}

    record Report(Map<String, Integer> stages, int earlyShapes, int largestGroup,
                  int starts, int earlyStarts, int references, String contents, String stableContents, String sections) {}

    private static final class Digest {
        private final MessageDigest hash;
        private final DataOutputStream out;

        Digest() {
            try {
                hash = MessageDigest.getInstance("SHA-256");
            } catch (NoSuchAlgorithmException ex) {
                throw new AssertionError(ex);
            }
            out = new DataOutputStream(new DigestOutputStream(OutputStream.nullOutputStream(), hash));
        }

        // Preserve all names, types and list order. Compound iteration order is unspecified.
        void add(Tag value) throws IOException { add(value, false); }

        // Separate writer processes can save at different game ticks. Ignore only the
        // value of a root LongTag, retaining its presence, type and every nested tag.
        void add(Tag value, boolean normalizeSaveTick) throws IOException {
            out.writeByte(value.getId());
            if (value instanceof CompoundTag compound) {
                out.writeInt(compound.size());
                for (String key : compound.keySet().stream().sorted().toList()) {
                    out.writeUTF(key);
                    var child = compound.get(key);
                    if (normalizeSaveTick && key.equals("LastUpdate") && child instanceof LongTag) {
                        out.writeByte(child.getId());
                        out.writeLong(0L);
                    } else {
                        add(child);
                    }
                }
            } else if (value instanceof ListTag list) {
                out.writeInt(list.size());
                for (int i = 0; i < list.size(); i++) add(list.get(i));
            } else {
                value.write(out);
            }
        }

        String finish() {
            return HexFormat.of().formatHex(hash.digest());
        }
    }

    static Report scan(ServerLevel level, List<ChunkPos> centers) throws IOException {
        var contents = new Digest();
        var stableContents = new Digest();
        var sections = new Digest();
        var stages = new TreeMap<String, Integer>();
        var shapes = new HashMap<CompoundTag, Integer>();
        int largest = 0, starts = 0, earlyStarts = 0, references = 0;
        var map = level.getChunkSource().chunkMap;
        for (var center : centers) {
            for (int dz = -11; dz <= 11; dz++) {
                for (int dx = -11; dx <= 11; dx++) {
                    var pos = new ChunkPos(center.x() + dx, center.z() + dz);
                    var tag = map.read(pos).join().orElseThrow(() -> new AssertionError("Missing " + pos));
                    if (tag.getInt("xPos").orElseThrow() != pos.x() || tag.getInt("zPos").orElseThrow() != pos.z()) {
                        throw new AssertionError("Wrong saved location at " + pos);
                    }
                    contents.add(tag);
                    stableContents.add(tag, true);
                    sections.add(tag.getList("sections").orElseThrow());
                    var status = tag.getString("status").orElseThrow();
                    stages.merge(status, 1, Integer::sum);
                    boolean early = status.equals("minecraft:structure_starts");
                    var structures = tag.getCompound("structures").orElseThrow();
                    var entries = structures.getCompound("starts").orElseThrow();
                    for (String key : entries.keySet()) {
                        var start = entries.getCompound(key).orElseThrow();
                        // 26.4.1 keys each start by structure ID. Pieces have their own IDs.
                        if (!start.getListOrEmpty("Children").isEmpty()) {
                            if (start.getInt("ChunkX").orElseThrow() != pos.x()
                                    || start.getInt("ChunkZ").orElseThrow() != pos.z()) {
                                throw new AssertionError("Misplaced structure " + key + " at " + pos);
                            }
                            starts++;
                            if (early) earlyStarts++;
                        }
                    }
                    references += structures.getCompound("References").orElseThrow().size();
                    if (early) {
                        // Shape grouping alone ignores x/z. Never alter the tag returned by storage.
                        var shape = tag.copy();
                        shape.remove("xPos");
                        shape.remove("zPos");
                        largest = Math.max(largest, shapes.merge(shape, 1, Integer::sum));
                    }
                }
            }
        }
        return new Report(stages, shapes.size(), largest, starts, earlyStarts, references,
                contents.finish(), stableContents.finish(), sections.finish());
    }

    static Map<String, String> reload(ServerLevel level, List<ChunkPos> centers) {
        var loaded = new TreeMap<String, String>();
        for (var pos : centers) {
            var chunk = level.getChunk(pos.x(), pos.z());
            if (!chunk.getBlockState(Terrain.marker(chunk)).is(Blocks.GOLD_BLOCK)) {
                throw new AssertionError("Missing gold marker after restart at " + pos);
            }
            loaded.put(pos.x() + "," + pos.z(), Terrain.fingerprint(level, chunk));
        }
        return loaded;
    }
}
