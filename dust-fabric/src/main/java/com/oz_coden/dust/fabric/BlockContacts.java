package com.oz_coden.dust.fabric;

import java.util.ArrayList;
import net.minecraft.core.BlockPos;
import net.minecraft.util.Mth;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.BlockGetter.BlockStepVisitor;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

/** Local traversal for Entity.checkInsideBlocks. Never cache block states or visitor results. */
public final class BlockContacts {
    private BlockContacts() {}

    public static boolean visit(Vec3 from, Vec3 to, AABB box, BlockStepVisitor visitor) {
        var session = FeatureTrial.CONTACTS.active();
        if (session == null) return BlockGetter.forEachBlockIntersectedBetween(from, to, box, visitor);
        double x = to.x - from.x;
        double y = to.y - from.y;
        double z = to.z - from.z;
        boolean still = x * x + y * y + z * z < Mth.square(1.0e-5F);
        if (!eligible(box.minX, box.maxX, x, still) || !eligible(box.minY, box.maxY, y, still)
                || !eligible(box.minZ, box.maxZ, z, still)) {
            session.fallback();
            return BlockGetter.forEachBlockIntersectedBetween(from, to, box, visitor);
        }

        session.record(still ? 1 : 0);
        Vec3 movement = still ? null : to.subtract(from);
        if (!session.verifying()) return scan(box, movement, visitor);

        // Only Minecraft invokes the real visitor, including any early exit and side effects.
        var expected = new ArrayList<BlockPos>();
        scan(box, movement, (pos, step) -> expected.add(pos.immutable()));
        var check = new Check(expected, visitor);
        boolean result = BlockGetter.forEachBlockIntersectedBetween(from, to, box, check);
        if (check.different || (result && check.next != expected.size())) session.mismatch();
        return result;
    }

    private static boolean eligible(double lo, double hi, double delta, boolean still) {
        if (!(lo >= -32_000_000 && hi <= 32_000_000 && hi >= lo && hi - lo <= 4)) return false;
        return still || (inside(lo, delta) && inside(hi, delta));
    }

    // Both ends of each face stay in the same open unit interval. The margin also
    // covers rounding when the engine reconstructs its corner from center and size.
    private static boolean inside(double end, double delta) {
        int cell = Mth.floor(end);
        double start = end - delta;
        return Math.min(start, end) > cell + 1.0e-6 && Math.max(start, end) < cell + 1 - 1.0e-6;
    }

    private static boolean scan(AABB box, Vec3 movement, BlockStepVisitor visitor) {
        if (movement != null) {
            // No grid plane is crossed. The final pass would only see duplicates.
            var initial = box.move(-movement.x, -movement.y, -movement.z);
            for (BlockPos pos : BlockPos.betweenCornersInDirection(initial, movement)) {
                if (!visitor.visit(pos, 0)) return false;
            }
            return true;
        }
        int x0 = Mth.floor(box.minX), x1 = Mth.floor(box.maxX);
        int y0 = Mth.floor(box.minY), y1 = Mth.floor(box.maxY);
        int z0 = Mth.floor(box.minZ), z1 = Mth.floor(box.maxZ);
        var pos = new BlockPos.MutableBlockPos();
        if (x0 == x1 && y0 == y1 && z0 == z1) return visitor.visit(pos.set(x0, y0, z0), 0);
        for (int z = z0; z <= z1; z++) {
            for (int y = y0; y <= y1; y++) {
                for (int x = x0; x <= x1; x++) {
                    if (!visitor.visit(pos.set(x, y, z), 0)) return false;
                }
            }
        }
        return true;
    }

    private static final class Check implements BlockStepVisitor {
        private final ArrayList<BlockPos> expected;
        private final BlockStepVisitor visitor;
        private int next;
        private boolean different;

        Check(ArrayList<BlockPos> expected, BlockStepVisitor visitor) {
            this.expected = expected;
            this.visitor = visitor;
        }

        @Override
        public boolean visit(BlockPos pos, int step) {
            if (step != 0 || next >= expected.size() || !expected.get(next).equals(pos)) different = true;
            next++;
            return visitor.visit(pos, step);
        }
    }
}
