package com.oz_coden.dust.fabric;

import com.oz_coden.dust.core.FlatSettings;
import io.netty.buffer.Unpooled;
import java.util.List;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.core.component.DataComponents;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.chunk.LevelChunk;

final class MemoryTest {
    private MemoryTest() {}

    private static void check(boolean ok, String name) {
        if (!ok) throw new AssertionError(name);
    }

    static void check(GameTestHelper test, BlockPos p) {
        var level = test.getLevel();
        try {
            var hooks = HookSwitches.parse(List.of("revisit: false", "xp: true"));
            check(hooks.size() == 2 && hooks.contains("SectionStampMixin") && hooks.contains("RevisitMixin"), "hooks");
            ServerOptions.apply(FlatSettings.yaml(List.of("preset: aggressive", "xp.group: false # override",
                    "feature.goals: false", "cache.entries: 2")));
            var cfg = ServerOptions.get();
            check(!cfg.xpGroup() && cfg.dropFilter() && cfg.dropRange() == 3 && !cfg.enabled().contains("goals")
                    && cfg.sharePackets() && cfg.revisit(), "overrides");
            for (var bad : List.of("cache.kib=0", "cache.entries=513", "drops.range=7", "drops.filter=no")) {
                try {
                    ServerOptions.apply(List.of(bad));
                    throw new AssertionError(bad);
                } catch (IllegalArgumentException expected) {
                    check(ServerOptions.get() == cfg, "partial apply");
                }
            }
            var a = level.getChunkAt(p);
            var b = level.getChunkAt(p.offset(16, 0, 0));
            write(a, 700, 1);
            write(b, 700, 1);
            check(RevisitCache.bytes() == 700 && RevisitCache.shared() == 1 && RevisitCache.pooled() == 1, "dedup");
            write(a, 700, 1);
            level.setBlock(p, Blocks.STONE.defaultBlockState(), 2);
            write(a, 700, 2);
            write(b, 700, 1);
            check(RevisitCache.bytes() == 1400 && RevisitCache.pooled() == 2, "isolated invalidation");
            level.setBlock(p, Blocks.AIR.defaultBlockState(), 2);
            RevisitCache.unload(level);
            check(RevisitCache.size() == 0 && RevisitCache.pooled() == 0 && RevisitCache.bytes() == 0, "unload");
            ServerOptions.apply(List.of("chunk.revisit=true", "cache.kib=1"));
            write(a, 700, 1);
            write(b, 700, 1);
            write(a, 1025, 2);
            check(RevisitCache.size() == 1 && RevisitCache.bytes() == 700 && RevisitCache.pooled() == 0, "byte cap");
            ServerOptions.apply(List.of("chunk.revisit=true", "cache.entries=1", "cache.share=true"));
            write(a, 700, 1);
            write(b, 700, 2);
            check(RevisitCache.size() == 1 && RevisitCache.pooled() == 1 && RevisitCache.bytes() == 700, "entry cap");
            ServerOptions.apply(List.of());
            check(RevisitCache.bytes() == 0 && RevisitCache.pooled() == 0, "reload");
            pair(level, p, "default");
            ServerOptions.apply(List.of("drops.range=3", "drops.filter=true"));
            for (var kind : List.of("match", "owner", "component", "limit", "item")) pair(level, p, kind);
        } finally {
            ServerOptions.apply(List.of());
        }
    }

    private static void write(LevelChunk chunk, int length, int value) {
        var out = new FriendlyByteBuf(Unpooled.buffer(length, length));
        try {
            RevisitCache.write(out, chunk, args -> {
                out.writeZero(length - 1).writeByte(value);
                return null;
            });
            check(out.writerIndex() == length && out.getByte(length - 1) == value, "stale bytes");
        } finally {
            out.release();
        }
    }

    private static void pair(ServerLevel level, BlockPos p, String kind) {
        int count = kind.equals("limit") ? 40 : 1;
        var a = new ItemEntity(level, p.getX(), p.getY(), p.getZ(), new ItemStack(Items.STONE, count), 0, 0, 0);
        var stack = new ItemStack(kind.equals("item") ? Items.DIRT : Items.STONE, count);
        if (kind.equals("component")) stack.set(DataComponents.CUSTOM_NAME, Component.literal("Dust"));
        var b = new ItemEntity(level, p.getX() + 1.2, p.getY(), p.getZ(), stack, 0, 0, 0);
        if (kind.equals("owner")) b.setTarget(UUID.randomUUID());
        try {
            check(level.addFreshEntity(a) && level.addFreshEntity(b), "spawn drops");
            a.setNoGravity(true);
            a.tickCount = 39;
            level.tickNonPassenger(a);
            check(a.tickCount == 40, "merge cadence");
            int left = a.isRemoved() ? 0 : a.getItem().getCount();
            int right = b.isRemoved() ? 0 : b.getItem().getCount();
            check(left + right == 2 * count && (left == 0 || right == 0) == kind.equals("match"), "merge " + kind);
        } finally {
            a.discard();
            b.discard();
        }
    }
}
