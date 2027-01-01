package com.oz_coden.dust.minecraft;

import com.oz_coden.dust.server.IndexBuffers;
import net.minecraft.util.BitStorage;
import net.minecraft.util.SimpleBitStorage;
import net.minecraft.world.level.chunk.GlobalPalette;
import net.minecraft.world.level.chunk.HashMapPalette;
import net.minecraft.world.level.chunk.LinearPalette;
import net.minecraft.world.level.chunk.Palette;
import net.minecraft.world.level.chunk.PaletteResize;
import net.minecraft.world.level.chunk.Strategy;

/** Reindex a section into a fresh save palette in first occurrence order. */
public final class PaletteIndices {
    private PaletteIndices() {}

    // At most one distinct value per cell. A global ID space can be much
    // larger than a section. This width is only for the temporary lookup table.
    public static int tableBits(int original, BitStorage storage, Palette<?> source, Strategy<?> strategy) {
        return original > 12 && storage.getClass() == SimpleBitStorage.class
                && storage.getSize() == IndexBuffers.LENGTH && strategy.entryCount() == IndexBuffers.LENGTH
                && source.getClass() == GlobalPalette.class ? 12 : original;
    }

    public static boolean supported(BitStorage storage, Palette<?> source, Palette<?> target, Strategy<?> strategy) {
        return storage.getClass() == SimpleBitStorage.class && storage.getSize() == IndexBuffers.LENGTH
                && strategy.entryCount() == IndexBuffers.LENGTH
                && target.getClass() == HashMapPalette.class && target.getSize() == 0
                && (source.getClass() == LinearPalette.class || source.getClass() == HashMapPalette.class
                    || source.getClass() == GlobalPalette.class);
    }

    public static <T> void encode(int[] indices, BitStorage storage, Palette<T> source, Palette<T> target) {
        storage.unpack(indices);
        var resize = PaletteResize.<T>noResizeExpected();
        int previous = -1;
        int packed = 0;
        for (int i = 0; i < indices.length; i++) {
            int index = indices[i];
            if (index != previous) {
                previous = index;
                packed = target.idFor(source.valueFor(index), resize);
            }
            indices[i] = packed;
        }
    }

    public static boolean samePalette(Palette<?> expected, Palette<?> actual) {
        if (expected.getSize() != actual.getSize()) return false;
        for (int i = 0; i < expected.getSize(); i++) {
            if (expected.valueFor(i) != actual.valueFor(i)) return false;
        }
        return true;
    }
}
