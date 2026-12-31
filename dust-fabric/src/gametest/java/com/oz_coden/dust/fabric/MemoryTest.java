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
import net.minecraft.world.entity.ExperienceOrb;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.phys.Vec3;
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
            var cpu = ServerOptions.parse(List.of("preset=aggressive", "priority=cpu"));
            var memory = ServerOptions.parse(List.of("preset=aggressive", "priority=memory"));
            check(!cpu.dropFilter() && !cpu.sharePackets() && cpu.packetEntries() == 128
                    && cpu.packetKiB() == 16384, "CPU profile");
            check(memory.dropFilter() && memory.sharePackets() && memory.packetEntries() == 32
                    && memory.packetKiB() == 2048, "memory profile");
            var adaptive = ServerOptions.parse(List.of("drops.range=6", "drops.adaptive=true",
                    "priority=cpu", "drops.filter=true", "cache.share=true", "cache.kib=27"));
            check(adaptive.effectiveRange(3) == 1 && adaptive.effectiveRange(4) == 3
                    && adaptive.effectiveRange(11) == 3 && adaptive.effectiveRange(12) == 6
                    && adaptive.dropFilter() && adaptive.sharePackets() && adaptive.packetKiB() == 27, "thresholds");
            var bare = HookSwitches.parse(List.of("server.mixins: false", "items: true"));
            check(!HookSwitches.allowed(bare, "com.oz_coden.dust.fabric.mixin.RestingItemMixin")
                    && !HookSwitches.allowed(bare, "com.oz_coden.dust.fabric.mixin.AttributeReadMixin")
                    && HookSwitches.allowed(bare, "com.oz_coden.dust.fabric.client.mixin.VisibilityMixin"),
                    "server hook isolation");
            var lean = HookSwitches.parse(List.of("server.trim: true", "uniform: true", "furnace: true", "items: true"));
            check(lean.contains("DecorationMixin") && lean.contains("AttributeReadMixin")
                    && !lean.contains("StrategyAccess") && !lean.contains("MachineHandleMixin")
                    && !lean.contains("SectionStampMixin") && lean.contains("IdleBrewingMixin")
                    && !lean.contains("IdleFurnaceMixin") && !lean.contains("VisibilityMixin"), "Trimmed server hooks");
            var only = HookSwitches.parse(List.of("server.trim: true", "crafter: true", "maps: true"));
            check(!only.contains("IdleCrafterMixin") && only.contains("IdleShulkerMixin")
                    && only.contains("IdleFurnaceMixin") && !only.contains("MachineDispatchMixin")
                    && !only.contains("MapColorMixin"), "Selective device and map hooks");
            var hopperHooks = HookSwitches.parse(List.of("hopper: false"));
            check(hopperHooks.equals(java.util.Set.of("HopperMixin", "InventoryChangeMixin", "DoubleInventoryMixin")),
                    "hopper hooks");
            var hooks = HookSwitches.parse(List.of("revisit: false", "xp: true"));
            check(hooks.size() == 1 && hooks.contains("RevisitMixin"), "shared stamp removed");
            check(!HookSwitches.available(bare, "items") && HookSwitches.available(lean, "items")
                    && !HookSwitches.available(lean, "paths") && !HookSwitches.available(only, "items"),
                    "availability diverged from trim");
            for (String name : DustServer.featureNames()) check(HookSwitches.available(java.util.Set.of(), name), name);
            ServerOptions.apply(FlatSettings.yaml(List.of("preset: aggressive", "xp.group: false # override",
                    "feature.goals: false", "cache.entries: 2")));
            var cfg = ServerOptions.get();
            check(!cfg.xpGroup() && cfg.dropFilter() && cfg.dropRange() == 3 && !cfg.enabled().contains("goals")
                    && cfg.sharePackets() && cfg.revisit(), "overrides");
            for (var bad : List.of("cache.kib=0", "cache.entries=513", "drops.range=7", "drops.filter=no",
                    "xp.rest=2", "cache.sample=fast", "drops.adaptive=auto")) {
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
            for (boolean sampled : new boolean[]{true, false}) {
                ServerOptions.apply(List.of("chunk.revisit=true", "cache.share=true", "cache.sample=" + sampled));
                // Identical length and sampled bytes. Only an unsampled byte differs.
                for (int repeat = 0; repeat < 2; repeat++) {
                    writeAt(a, 1);
                    writeAt(b, 2);
                }
                check(RevisitCache.bytes() == 1400 && RevisitCache.shared() == 0, "sample collision");
            }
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
            ServerOptions.apply(List.of("drops.range=6", "drops.adaptive=true"));
            pair(level, p, "sparse");
            density(level, p);
            orbs(level, p);
            ServerOptions.apply(List.of("drops.range=3", "drops.filter=true"));
            for (var kind : List.of("match", "owner", "component", "limit", "item")) pair(level, p, kind);
        } finally {
            ServerOptions.apply(List.of());
        }
    }

    private static void writeAt(LevelChunk chunk, int value) {
        var out = new FriendlyByteBuf(Unpooled.buffer(700, 700));
        try {
            RevisitCache.write(out, chunk, args -> {
                out.writeZero(700).setByte(11, value);
                return null;
            });
            check(out.getByte(11) == value, "wrong payload");
        } finally {
            out.release();
        }
    }

    private static void density(ServerLevel level, BlockPos p) {
        var items = new ItemEntity[6];
        try {
            for (int i = 0; i < items.length; i++) {
                var e = new ItemEntity(level, p.getX() + (i == 0 ? 0 : i == 5 ? 2.6 : 1.2),
                        p.getY(), p.getZ(), new ItemStack(Items.STONE), 0, 0, 0);
                items[i] = e;
                check(level.addFreshEntity(e), "density spawn");
                e.setNoGravity(true);
            }
            items[0].tickCount = 39;
            level.tickNonPassenger(items[0]);
            int count = 0, alive = 0;
            for (var item : items) if (!item.isRemoved()) {
                count += item.getItem().getCount();
                alive++;
            }
            check(count == 6 && alive < 6 && !items[5].isRemoved() && items[5].getItem().getCount() == 1,
                    "adaptive range");
        } finally {
            for (var item : items) if (item != null) item.discard();
        }
    }

    private static void orbs(ServerLevel level, BlockPos p) {
        ServerOptions.apply(List.of("xp.rest=true"));
        level.setBlock(p.below(), Blocks.STONE.defaultBlockState(), 2);
        var orb = new ExperienceOrb(level, new Vec3(p.getX() + 0.5, p.getY(), p.getZ() + 0.5), Vec3.ZERO, 3);
        try {
            check(level.addFreshEntity(orb), "orb spawn");
            orb.setDeltaMovement(0.03, 0, 0);
            for (int i = 0; i < 100; i++) level.tickNonPassenger(orb);
            check(orb.onGround() && orb.tickCount == 100, "grounded orb");
            check(OrbRest.skipped() == 3 && !orb.isRemoved() && orb.getValue() == 3, "orb rest " + OrbRest.skipped());
            orb.setDeltaMovement(0.1, 0, 0);
            check(!OrbRest.skip(orb), "moving orb");
        } finally {
            orb.discard();
            level.setBlock(p.below(), Blocks.AIR.defaultBlockState(), 2);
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
