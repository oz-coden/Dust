package com.oz_coden.dust.minecraft;

import net.minecraft.world.level.chunk.LevelChunkSection;

/** A mutation token shared by collision, fluid and packet caches. Never retain the section. */
public interface SectionStamp {
    Object dust$stamp();

    /** Interior resting items only. Other caches always use the whole-section stamp. */
    default Object dust$restStamp(int x, int y, int z) {
        return dust$stamp();
    }

    /** A missing provider invalidates the entire packet, including unchanged sections. */
    static Object[] capture(LevelChunkSection[] sections) {
        var tokens = new Object[sections.length];
        for (int i = 0; i < sections.length; i++) {
            if (!(sections[i] instanceof SectionStamp provider)) return null;
            tokens[i] = provider.dust$stamp();
        }
        return tokens;
    }

    static boolean matches(LevelChunkSection[] sections, Object[] tokens) {
        if (tokens == null || sections.length != tokens.length) return false;
        for (int i = 0; i < sections.length; i++) {
            if (!(sections[i] instanceof SectionStamp provider) || tokens[i] != provider.dust$stamp()) return false;
        }
        return true;
    }
}
