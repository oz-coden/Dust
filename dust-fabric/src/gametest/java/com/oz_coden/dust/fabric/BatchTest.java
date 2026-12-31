package com.oz_coden.dust.fabric;

import io.netty.buffer.Unpooled;
import java.util.Arrays;
import java.util.List;
import com.oz_coden.dust.server.ServerPolicy.Search;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.protocol.game.ClientboundLevelChunkPacketData;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.Container;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.entity.decoration.ArmorStand;
import net.minecraft.world.entity.decoration.GlowItemFrame;
import net.minecraft.world.entity.decoration.ItemFrame;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.ChestBlock;
import net.minecraft.world.level.block.HopperBlock;
import net.minecraft.world.level.block.entity.HopperBlockEntity;
import net.minecraft.world.level.block.state.properties.ChestType;
import net.minecraft.world.level.chunk.LevelChunk;

public final class BatchTest {
    private BatchTest() {}

    private static void require(boolean ok, String message) {
        if (!ok) throw new AssertionError(message);
    }

    static void check(GameTestHelper test) {
        var level = test.getLevel();
        var origin = test.absolutePos(BlockPos.ZERO);
        var p = new BlockPos((origin.getX() & ~15) + 7, (origin.getY() & ~15) + 88, (origin.getZ() & ~15) + 7);
        try {
            ServerOptions.apply(List.of("preset=performance"));
            var defaults = ServerOptions.get();
            require(defaults.chestAmount() == 1 && !defaults.wake() && !defaults.revisit()
                    && defaults.distant() == 1 && defaults.push() == 1 && defaults.frames() == 1
                    && defaults.paintings() == 1 && defaults.stands() == 1 && !defaults.xpGroup()
                    && !defaults.watchSources() && !defaults.watchFull() && !defaults.watchMachines() && !defaults.combineXp(), "preset changed timing");
            var bulk = ServerOptions.parse(List.of("preset=bulk", "hopper.amount=12", "hopper.storageSleep=false"));
            require(bulk.route() && bulk.linkAmount() == 64 && bulk.intake() == 64 && bulk.amount() == 12
                    && !bulk.storageSleep() && !bulk.crossChunks() && bulk.relayIdle() == 8, "bulk overrides");
            var defaults14 = ServerOptions.parse(List.of("preset=bulk"));
            var experimental = ServerOptions.parse(List.of("hopper.virtual=true", "drops.pile=true", "drops.fit=true"));
            if (defaults14.pileDrops() || defaults14.fitDrops() || defaults14.virtualRoute()
                    || !experimental.route() || !experimental.virtualRoute() || !experimental.pileDrops()
                    || !experimental.fitDrops()) throw new AssertionError("batch14 switches");
            var cpu = ServerOptions.parse(List.of("priority=cpu", "drops.autoIndex=true"));
            var mem = ServerOptions.parse(List.of("priority=memory", "drops.autoIndex=true"));
            var manual = ServerOptions.parse(List.of("drops.autoIndex=true", "drops.index=false", "drops.grid=false"));
            require(cpu.search(64, true, 1) == Search.TYPE && mem.search(64, true, 1) == Search.SCAN
                    && cpu.search(256, false, 16) == Search.GRID && cpu.search(256, false, 1) == Search.SCAN
                    && manual.search(256, true, 16) == Search.SCAN, "index selection");
            for (String key : List.of("hopper.chestAmount=65", "hopper.wake=yes", "mob.push=0", "mob.distant=21",
                    "decor.mapEvery=0", "decor.mapEvery=7", "leaves.fast=1", "decor.frames=-1", "decor.paintings=100", "decor.stands=0", "chunk.revisit=always", "xp.group=1",
                    "hopper.sources=1", "hopper.full=always", "hopper.machines=2", "xp.combine=yes",
                    "hopper.linkAmount=65", "hopper.intake=0", "hopper.route=1", "hopper.routeCache=maybe",
                    "hopper.routeLimit=0", "hopper.routeLimit=128", "hopper.crossChunks=maybe",
                    "hopper.virtual=invalid", "drops.fit=invalid", "drops.pile=invalid", "hopper.storageSleep=yes", "hopper.relayIdle=0", "hopper.relayIdle=65", "drops.autoIndex=1",
                    "hopper.autoWatch=2", "drops.index=x", "drops.grid=-1", "cache.sections=0", "xp.ground=yes")) {
                try {
                    ServerOptions.apply(List.of("preset=vanilla", key));
                    throw new AssertionError(key);
                } catch (IllegalArgumentException expected) {
                    require(ServerOptions.get() == defaults, "partial reload");
                }
            }
            require(defaults.mapEvery() == 1 && !defaults.fastLeaves(), "map and leaf defaults");
            for (int stride = 1; stride <= 6; stride++) {
                for (int id = -6; id <= 6; id++) {
                    var cadence = new com.oz_coden.dust.server.MapCadence();
                    require(cadence.due(5, stride, id), "initial map");
                    int sampled = 0;
                    for (int i = 0; i < 60; i++) if (cadence.due(5, stride, id)) sampled++;
                    require(sampled == 60 / stride && cadence.due(6, stride, id), "map replacement");
                    require(cadence.due(6, 1, id), "map reset");
                }
            }
            decay(level, p.above(40));
            chest(level, p, false);
            chest(level, p, true);
            wake(level, p);
            entities(level, p.above(5));
            packets(level, p.above(10));
            ExperienceTest.check(test, p.above(15));
            MemoryTest.check(test, p.above(20));
            InventoryTest.check(level, p.above(25));
            TransportTest.check(level, p.above(30));
            DensityTest.check(level, p.above(35));
        } finally {
            ServerOptions.apply(List.of());
        }
    }

    private static void decay(ServerLevel level, BlockPos pos) {
        var leaf = Blocks.OAK_LEAVES.defaultBlockState()
                .setValue(net.minecraft.world.level.block.LeavesBlock.DISTANCE, 1);
        var persistent = leaf.setValue(net.minecraft.world.level.block.LeavesBlock.PERSISTENT, true);
        for (boolean enabled : List.of(false, true)) {
            ServerOptions.apply(List.of("leaves.fast=" + enabled));
            for (var state : List.of(leaf, persistent)) {
                level.setBlock(pos, state, 2);
                state.tick(level, pos, net.minecraft.util.RandomSource.create(37L));
                require(level.isEmptyBlock(pos) == (state == leaf && enabled), "leaf decay");
                level.removeBlock(pos, false);
            }
        }
        level.setBlock(pos.below(), Blocks.OAK_LOG.defaultBlockState(), 2);
        level.setBlock(pos, leaf, 2);
        leaf.tick(level, pos, net.minecraft.util.RandomSource.create(37L));
        require(level.getBlockState(pos) == leaf, "supported leaves");
        level.removeBlock(pos, false);
        level.removeBlock(pos.below(), false);
    }

    private static void chest(ServerLevel level, BlockPos p, boolean pair) {
        var state = TuningTest.setup(level, p);
        var h = (HopperBlockEntity) level.getBlockEntity(p);
        var q = p.below();
        var chest = Blocks.CHEST.defaultBlockState().setValue(ChestBlock.FACING, Direction.NORTH);
        if (pair) {
            chest = chest.setValue(ChestBlock.TYPE, ChestType.LEFT);
            level.setBlock(q.east(), chest.setValue(ChestBlock.TYPE, ChestType.RIGHT), 2);
        }
        level.setBlock(q, chest, 2);
        var dst = ChestBlock.getContainer((ChestBlock) Blocks.CHEST, level.getBlockState(q), level, q, true);
        require(dst != null && dst.getContainerSize() == (pair ? 54 : 27), "chest shape");
        ServerOptions.apply(List.of("hopper.amount=4"));
        h.setItem(0, new ItemStack(Items.STONE, 6));
        HopperBlockEntity.pushItemsTick(level, p, state, h);
        require(TuningTest.count(dst) == 1, "barrel setting leaked");
        for (int amount : new int[]{2, 4, 16, 64}) {
            ServerOptions.apply(List.of("hopper.chestAmount=" + amount, "hopper.full=true", "hopper.sources=true"));
            for (int stock : new int[]{1, 3, 4, 5, 16, 64}) {
                for (int free : new int[]{0, 1, 2, 3, 4, 8, 16, 63}) {
                    for (int kind = 0; kind < 3; kind++) {
                        h.clearContent();
                        for (int j = 0; j < 9; j++) HopperBlockEntity.pushItemsTick(level, p, state, h);
                        for (int i = 0; i < dst.getContainerSize(); i++) dst.setItem(i, new ItemStack(Items.STONE, 64));
                        int slot = pair ? 26 : 0;
                        dst.setItem(slot, new ItemStack(kind == 2 ? Items.DIRT : Items.STONE,
                                64 - (kind == 1 ? free / 2 : free)));
                        if (kind == 1) dst.setItem(slot + 1, new ItemStack(Items.STONE, 64 - (free + 1) / 2));
                        h.setItem(2, new ItemStack(Items.STONE, stock));
                        int before = TuningTest.count(dst);
                        int moved = kind == 2 ? 0 : Math.min(free, Math.min(amount, stock));
                        HopperBlockEntity.pushItemsTick(level, p, state.setValue(HopperBlock.ENABLED, false), h);
                        require(TuningTest.count(h) == stock, "powered chest transfer");
                        HopperBlockEntity.pushItemsTick(level, p, state, h);
                        require(TuningTest.count(dst) == before + moved && TuningTest.count(h) == stock - moved,
                                "chest count " + pair + "/" + amount + "/" + stock + "/" + free + "/" + kind);
                        if (kind == 2) require(dst.getItem(slot).is(Items.DIRT), "mixed stacks");
                    }
                }
            }
        }
        h.clearContent();
        dst.clearContent();
        clear(level, p);
        if (pair) level.setBlock(q.east(), Blocks.AIR.defaultBlockState(), 2);
    }

    private static void clear(ServerLevel level, BlockPos p) {
        for (int y = -1; y <= 1; y++) level.setBlock(p.above(y), Blocks.AIR.defaultBlockState(), 2);
    }

    private static void wake(ServerLevel level, BlockPos p) {
        var q = p.east(3);
        var state = TuningTest.setup(level, p);
        TuningTest.setup(level, q);
        var a = (HopperBlockEntity) level.getBlockEntity(p);
        var b = (HopperBlockEntity) level.getBlockEntity(q);
        var source = (Container) level.getBlockEntity(p.above());
        ServerOptions.apply(List.of("hopper.wake=true", "hopper.idle=8"));
        for (int wait = 1; wait <= 64; wait++) {
            a.clearContent();
            for (int j = 0; j < 8 + wait; j++) {
                HopperBlockEntity.pushItemsTick(level, p, state, a);
                HopperBlockEntity.pushItemsTick(level, q, state, b);
            }
            source.setItem(0, new ItemStack(Items.STONE));
            HopperBlockEntity.pushItemsTick(level, p, state, a);
            require(TuningTest.count(a) == 1 && source.isEmpty() && b.isEmpty(), "barrel wake " + wait);
        }
        level.setBlock(q.above(), Blocks.AIR.defaultBlockState(), 2);
        level.setBlock(q.above(), Blocks.BARREL.defaultBlockState(), 2);
        ((Container) level.getBlockEntity(q.above())).setItem(0, new ItemStack(Items.STONE));
        HopperBlockEntity.pushItemsTick(level, q, state, b);
        require(TuningTest.count(b) == 1, "barrel replaced");
        a.clearContent();
        b.clearContent();
        clear(level, p);
        clear(level, q);
    }

    private static void entities(ServerLevel level, BlockPos p) {
        var pig = EntityTypes.PIG.create(level, EntitySpawnReason.COMMAND);
        pig.snapTo(p.getX(), p.getY(), p.getZ(), 0, 0);
        ServerOptions.apply(List.of("mob.distant=5", "mob.push=4", "decor.frames=4", "decor.stands=4"));
        int ai = 0;
        int push = 0;
        for (int t = 1; t <= 20; t++) {
            pig.tickCount = t;
            if (Livestock.pause(pig)) ai++;
            if (Livestock.pausePush(pig)) push++;
        }
        require(ai == 16 && push == 15, "livestock cadence");
        pig.setBaby(true);
        for (int t = 1; t <= 20; t++) {
            pig.tickCount = t;
            require(!Livestock.pause(pig) && !Livestock.pausePush(pig), "baby");
        }
        pig.discard();
        int skipped = 0;
        for (int i = 0; i < 4; i++) {
            var frame = new ItemFrame(level, p, Direction.SOUTH);
            frame.setId(1000 + i);
            level.tickNonPassenger(frame);
            if (frame.tickCount == 0) skipped++;
            frame.setItem(new ItemStack(Items.STONE), false);
            require(!EntityCadence.pauseDecoration(level, frame), "filled frame");
            frame.discard();
        }
        require(skipped == 3, "frame cadence");
        var glow = new GlowItemFrame(level, p, Direction.SOUTH);
        require(!EntityCadence.pauseDecoration(level, glow), "glow frame");
        glow.discard();
        var stand = new ArmorStand(level, p.getX(), p.getY(), p.getZ());
        require(!EntityCadence.pauseDecoration(level, stand), "gravity");
        stand.discard();
    }

    private static byte[] bytes(LevelChunk chunk) {
        var buf = new ClientboundLevelChunkPacketData(chunk).getReadBuffer();
        try {
            byte[] result = new byte[buf.readableBytes()];
            buf.readBytes(result);
            return result;
        } finally {
            buf.release();
        }
    }

    private static void packets(ServerLevel level, BlockPos p) {
        var chunk = level.getChunkAt(p);
        var stone = Blocks.STONE.defaultBlockState();
        var dirt = Blocks.DIRT.defaultBlockState();
        level.setBlock(p, stone, 2);
        level.setBlock(p, dirt, 2);
        byte[] a = bytes(chunk);
        level.setBlock(p, stone, 2);
        byte[] b = bytes(chunk);
        require(!Arrays.equals(a, b) && RevisitCache.size() == 0, "packet controls");
        ServerOptions.apply(List.of("chunk.revisit=true", "cache.share=true", "cache.sections=true"));
        for (int n : new int[]{1, 8, 16, 64}) {
            for (int i = 0; i < 64; i++) {
                if (i % n == 0) level.setBlock(p, (i / n & 1) == 0 ? dirt : stone, 2);
                require(Arrays.equals(bytes(chunk), (i / n & 1) == 0 ? a : b), "stale packet " + n + "/" + i);
            }
        }
        require(RevisitCache.size() == 1, "cache missing");
        ServerOptions.apply(List.of("chunk.revisit=true"));
        int[] writes = {0};
        for (int i = 0; i < 64; i++) {
            if (i < 16) level.setBlock(p, (i & 1) == 0 ? dirt : stone, 2);
            var expected = i < 16 && (i & 1) == 0 ? a : b;
            var buf = new FriendlyByteBuf(Unpooled.buffer(expected.length, expected.length));
            try {
                RevisitCache.write(buf, chunk, args -> {
                    writes[0]++;
                    ClientboundLevelChunkPacketData.extractChunkData((FriendlyByteBuf) args[0], (LevelChunk) args[1]);
                    return null;
                });
                byte[] result = new byte[buf.readableBytes()];
                buf.readBytes(result);
                require(Arrays.equals(expected, result), "adaptive packet " + i);
            } finally {
                buf.release();
            }
        }
        require(writes[0] == 21, "cache recovery " + writes[0]);
        ServerOptions.apply(List.of());
        require(RevisitCache.size() == 0, "cache retained");
        level.setBlock(p, Blocks.AIR.defaultBlockState(), 2);
    }
}
