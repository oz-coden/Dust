package com.oz_coden.dust.fabric.client;

import java.util.IdentityHashMap;
import java.util.List;
import net.minecraft.client.renderer.item.ItemModel;
import net.minecraft.client.renderer.item.ItemStackRenderState;
import net.minecraft.client.resources.model.geometry.BakedQuad;
import net.minecraft.client.resources.model.geometry.ItemQuads;
import net.minecraft.core.Direction;
import org.joml.Vector3f;
import org.joml.Vector3fc;

/** One baked front face. Owned by the renderer, so atlas coordinates expire on resource reload. */
public final class FlatIcon {
    private final IdentityHashMap<ItemModel, ItemStackRenderState> icons = new IdentityHashMap<>();

    public ItemStackRenderState get(ItemModel model, ItemQuads geometry, boolean block) {
        if (icons.containsKey(model)) return icons.get(model);
        if (icons.size() >= 256) return null;
        var icon = bake(geometry, block);
        icons.put(model, icon);
        return icon;
    }

    private static ItemStackRenderState bake(ItemQuads geometry, boolean block) {
        if (!geometry.translucent().isEmpty() || block && geometry.solid().size() != 6) return null;
        BakedQuad front = null;
        int faces = 0;
        for (var q : geometry.solid()) {
            int bit = 1 << q.direction().ordinal();
            if (block && (faces & bit) != 0) return null;
            faces |= bit;
            if (q.direction() != Direction.NORTH) continue;
            if (front != null) return null;
            int corners = 0;
            for (int i = 0; i < 4; i++) {
                var v = q.position(i);
                if ((v.x() != 0 && v.x() != 1) || (v.y() != 0 && v.y() != 1)
                        || v.z() != q.position0().z() || (block && v.z() != 0)) return null;
                corners |= 1 << ((int) v.x() + 2 * (int) v.y());
            }
            if (corners != 15) return null;
            front = q;
        }
        if (front == null) return null;
        // Local north faces the viewer. Retain the baked UV winding and material.
        var face = new BakedQuad(point(front.position0()), point(front.position1()), point(front.position2()),
                point(front.position3()), front.packedUV0(), front.packedUV1(), front.packedUV2(), front.packedUV3(),
                Direction.NORTH, front.materialInfo());
        var icon = new ItemStackRenderState();
        var layer = icon.newLayer();
        layer.setQuads(ItemQuads.split(List.of(face)));
        var bounds = new Vector3fc[]{face.position0(), face.position1(), face.position2(), face.position3()};
        layer.setExtents(() -> bounds);
        return icon;
    }

    private static Vector3fc point(Vector3fc v) {
        // Same depth as a generated sprite face. The centre plane intersects the frame backing.
        return new Vector3f(v.x(), v.y(), 7.5f / 16);
    }
}
