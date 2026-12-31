package com.oz_coden.dust.fabric;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.oz_coden.dust.server.ServerPolicy;
import com.oz_coden.dust.server.ServerPolicy.Search;
import java.util.ArrayList;
import java.util.BitSet;
import java.util.Collection;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.function.Predicate;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.Item;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.AABB;

/** A bounded, ordered broad phase for one vanilla merge query. Exact box and merge tests remain in Minecraft. */
public final class DropIndex {
    public interface Member {
        void dust$watch(Token token);
        void dust$moved(AABB before, AABB after);
    }

    // The member never retains its old section, level or peers.
    public static final class Token {
        private final boolean grid;
        private boolean dirty;

        Token(boolean grid) { this.grid = grid; }

        public void invalidate() { dirty = true; }

        public void move(AABB a, AABB b) {
            if (grid && !dirty && (cell(a.minX) != cell(b.minX) || cell(a.maxX) != cell(b.maxX)
                    || cell(a.minZ) != cell(b.minZ) || cell(a.maxZ) != cell(b.maxZ))) dirty = true;
        }
    }

    private record Query(AABB box, Item kind, long tick) {}
    private static final ScopedValue<Query> ACTIVE = ScopedValue.newInstance();
    private static long queries, examined, selected;
    private static int generation;
    private final ServerPolicy policy;
    private final Token token;
    private final List<ItemEntity> ordered;
    private final IdentityHashMap<Item, List<ItemEntity>> types;
    private final BitSet[] cells;
    private boolean supported;

    static void reset() { generation++; queries = examined = selected = 0; }
    public static long tick() { return ACTIVE.get().tick; }
    public static int generation() { return generation; }
    static long queries() { return queries; }
    static long examined() { return examined; }
    static long selected() { return selected; }

    public static List<ItemEntity> query(ItemEntity source, Level world, Class<ItemEntity> type,
            AABB box, Predicate<? super ItemEntity> filter, Operation<List<ItemEntity>> original) {
        var p = ServerOptions.get();
        if ((!p.indexDrops() && !p.gridDrops()) || source.getClass() != ItemEntity.class
                || world.getClass() != ServerLevel.class || !((ServerLevel) world).getServer().isSameThread()
                || type != ItemEntity.class || source.level() != world || source.getItem().isEmpty()) {
            return original.call(world, type, box, filter);
        }
        return ScopedValue.where(ACTIVE, new Query(box, source.getItem().getItem(), world.getGameTime()))
                .call(() -> original.call(world, type, box, filter));
    }

    public static boolean active(AABB box) { return ACTIVE.isBound() && ACTIVE.get().box == box; }
    private static int cell(double coordinate) { return Mth.floor(coordinate) >> 2; }

    // Project every touched cell onto a 4x4 torus. Aliasing adds false positives, never misses.
    private static int mask(AABB box) {
        int x0 = cell(box.minX), x1 = cell(box.maxX);
        int z0 = cell(box.minZ), z1 = cell(box.maxZ);
        if (x1 - x0 >= 4 || z1 - z0 >= 4) return 65535;
        int bits = 0;
        for (int z = z0; z <= z1; z++) for (int x = x0; x <= x1; x++) {
            bits |= 1 << ((x & 3) + 4 * (z & 3));
        }
        return bits;
    }

    public DropIndex(Collection<?> entries) {
        policy = ServerOptions.get();
        // A bounded sample estimates diversity. It never excludes a possible match.
        int sampled = 0, same = 0, occupied = 0, index = 0;
        int size = entries.size();
        Item first = null;
        boolean valid = true;
        for (Object entry : entries) {
            if (entry.getClass() != ItemEntity.class || ((ItemEntity) entry).getItem().isEmpty()) {
                valid = false;
                break;
            }
            // Sample short runs across insertion order to also catch alternating types and late arrivals.
            if (policy.autoIndex() && sampled < 64 && index++ * 16 >= (sampled >> 2) * size) {
                var drop = (ItemEntity) entry;
                var kind = drop.getItem().getItem();
                if (sampled++ == 0) first = kind;
                if (first == kind) same++;
                occupied |= mask(drop.getBoundingBox());
            }
        }
        var mode = valid ? policy.search(entries.size(), same * 8 <= sampled * 7, Integer.bitCount(occupied)) : Search.SCAN;
        boolean grid = mode == Search.GRID || mode == Search.BOTH;
        token = new Token(grid);
        types = mode == Search.TYPE || mode == Search.BOTH ? new IdentityHashMap<>() : null;
        cells = grid ? new BitSet[16] : null;
        ordered = grid ? new ArrayList<>(entries.size()) : List.of();
        if (mode == Search.SCAN) return;
        for (Object entry : entries) {
            var item = (ItemEntity) entry;
            ((Member) item).dust$watch(token);
            if (types != null) types.computeIfAbsent(item.getItem().getItem(), k -> new ArrayList<>()).add(item);
            if (cells != null) {
                for (int m = mask(item.getBoundingBox()); m != 0; m &= m - 1) {
                    int i = Integer.numberOfTrailingZeros(m);
                    if (cells[i] == null) cells[i] = new BitSet(entries.size());
                    cells[i].set(ordered.size());
                }
                ordered.add(item);
            }
        }
        supported = true;
    }

    public boolean stale() { return token.dirty || policy != ServerOptions.get(); }

    public Collection<?> select(Collection<?> all) {
        if (!supported || (cells != null && all.size() != ordered.size())) {
            queries++;
            examined += all.size();
            selected += all.size();
            return all;
        }
        Query q = ACTIVE.get();
        List<ItemEntity> result = types == null ? ordered : types.getOrDefault(q.kind, List.of());
        // A short type list is cheaper than building the spatial union.
        if (cells != null && result.size() >= 32) {
            var bits = new BitSet(ordered.size());
            for (int m = mask(q.box); m != 0; m &= m - 1) {
                var bucket = cells[Integer.numberOfTrailingZeros(m)];
                if (bucket != null) bits.or(bucket);
            }
            var nearby = new ArrayList<ItemEntity>(Math.min(bits.cardinality(), result.size()));
            for (int i = bits.nextSetBit(0); i >= 0; i = bits.nextSetBit(i + 1)) {
                var item = ordered.get(i);
                if (types == null || item.getItem().getItem() == q.kind) nearby.add(item);
            }
            result = nearby;
        }
        queries++;
        examined += all.size();
        selected += result.size();
        return result;
    }
}
