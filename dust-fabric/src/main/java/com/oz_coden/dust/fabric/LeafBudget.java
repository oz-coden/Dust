package com.oz_coden.dust.fabric;

import java.util.ArrayDeque;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.gamerules.GameRules;

/** Bounds optional early decay across dimensions. Excess work stays eligible for vanilla random ticks. */
public final class LeafBudget {
    private record Pending(ServerLevel level, BlockPos pos, BlockState state) {}
    private static final ArrayDeque<Pending> WAITING = new ArrayDeque<>();
    private static int used;

    private LeafBudget() {}

    static void clear() { WAITING.clear(); used = 0; }
    static void unload(ServerLevel level) { WAITING.removeIf(p -> p.level == level); }

    public static void decay(ServerLevel level, BlockPos pos, BlockState state, RandomSource random) {
        if (used < ServerOptions.get().leafBudget()) {
            used++;
            state.randomTick(level, pos, random);
        } else if (WAITING.size() < 4096) {
            WAITING.add(new Pending(level, pos.immutable(), state));
        }
    }

    private static boolean loaded(ServerLevel level, BlockPos pos) {
        for (int x = (pos.getX() - 1) >> 4; x <= (pos.getX() + 1) >> 4; x++) {
            for (int z = (pos.getZ() - 1) >> 4; z <= (pos.getZ() + 1) >> 4; z++) {
                if (level.getChunkSource().getChunkNow(x, z) == null) return false;
            }
        }
        return true;
    }

    static void begin() {
        used = 0;
        while (used < ServerOptions.get().leafBudget() && !WAITING.isEmpty()) {
            var task = WAITING.remove();
            used++;
            var level = task.level;
            var pos = task.pos;
            if (!ServerOptions.get().fastLeaves() || !level.isPositionEntityTicking(pos)
                    || level.getGameRules().get(GameRules.RANDOM_TICK_SPEED) <= 0
                    || !loaded(level, pos)
                    || level.getBlockState(pos) != task.state) continue;
            // Recompute distance before removal in case support was restored while waiting.
            task.state.tick(level, pos, level.getRandom());
            if (level.getBlockState(pos) == task.state) task.state.randomTick(level, pos, level.getRandom());
        }
    }
}
