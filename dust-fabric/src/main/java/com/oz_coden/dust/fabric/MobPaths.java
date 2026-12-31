package com.oz_coden.dust.fabric;

import com.oz_coden.dust.server.FeatureTrial;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import java.util.ArrayList;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.pathfinder.Node;
import net.minecraft.world.level.pathfinder.Path;

/** Only reconstruct a route after Minecraft has selected its final node. */
public final class MobPaths {
    private static final int LIMIT = 4096;

    private MobPaths() {}

    public static Path assemble(Node end, BlockPos target, boolean reached, Operation<Path> original) {
        var session = FeatureTrial.PATHS.active();
        if (session != null) {
            var candidate = build(end, target, reached);
            if (candidate != null) {
                session.record(candidate.getNodeCount());
                if (!session.verifying()) return candidate;
                var reference = original.call(end, target, reached);
                if (!identical(reference, candidate)) session.mismatch();
                return reference;
            }
            session.fallback();
        }
        return original.call(end, target, reached);
    }

    static Path build(Node end, BlockPos target, boolean reached) {
        if (end == null || target == null) return null;
        int size = 0;
        for (var node = end; node != null; node = node.cameFrom) {
            if (++size > LIMIT) return null;
        }
        // Path truncates and replaces entries in place. Give every result its own mutable list.
        var nodes = new ArrayList<Node>(size);
        for (int i = 0; i < size; i++) nodes.add(null);
        int index = size;
        for (var node = end; node != null; node = node.cameFrom) {
            if (index == 0) return null;
            nodes.set(--index, node);
        }
        return index == 0 ? new Path(nodes, target, reached) : null;
    }

    static boolean identical(Path reference, Path candidate) {
        if (reference == null || reference.getNodeCount() != candidate.getNodeCount()
                || reference.getTarget() != candidate.getTarget() || reference.canReach() != candidate.canReach()
                || reference.getNextNodeIndex() != candidate.getNextNodeIndex()
                || Float.floatToRawIntBits(reference.getDistToTarget())
                   != Float.floatToRawIntBits(candidate.getDistToTarget())) return false;
        for (int i = 0; i < reference.getNodeCount(); i++) {
            if (reference.getNode(i) != candidate.getNode(i)) return false;
        }
        return true;
    }
}
