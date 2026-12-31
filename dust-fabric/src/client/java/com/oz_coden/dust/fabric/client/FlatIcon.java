package com.oz_coden.dust.fabric.client;

import com.oz_coden.dust.fabric.client.mixin.StaticModelAccess;
import java.util.IdentityHashMap;
import java.util.List;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.item.CuboidItemModelWrapper;
import net.minecraft.client.renderer.item.ItemModel;
import net.minecraft.client.renderer.item.ItemStackRenderState;
import net.minecraft.client.resources.model.geometry.BakedQuad;
import net.minecraft.client.resources.model.geometry.ItemQuads;
import net.minecraft.core.Direction;
import net.minecraft.core.component.DataComponents;
import net.minecraft.world.item.Items;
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

    private ItemStackRenderState bake(ItemQuads geometry, boolean block) {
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
        // Reuse vanilla's generated sprite depth and winding. Keep the source UVs and material.
        var vertices = sprite();
        if (vertices == null) return null;
        var face = new BakedQuad(vertices[corner(front, 0)], vertices[corner(front, 1)],
                vertices[corner(front, 2)], vertices[corner(front, 3)], front.packedUV0(),
                front.packedUV1(), front.packedUV2(), front.packedUV3(), Direction.NORTH, front.materialInfo());
        var icon = new ItemStackRenderState();
        var layer = icon.newLayer();
        layer.setQuads(ItemQuads.split(List.of(face)));
        var bounds = new Vector3fc[]{face.position0(), face.position1(), face.position2(), face.position3()};
        layer.setExtents(() -> bounds);
        return icon;
    }

    private Vector3fc[] positions;
    private boolean resolved;

    private static int corner(BakedQuad face, int index) {
        var v = face.position(index);
        return (int) v.x() + 2 * (int) v.y();
    }

    private Vector3fc[] sprite() {
        if (resolved) return positions;
        resolved = true;
        // Use a common flat item as a geometry template. Custom packs may replace it.
        var id = Items.DIAMOND.getDefaultInstance().get(DataComponents.ITEM_MODEL);
        if (id == null) return null;
        var sprite = Minecraft.getInstance().getModelManager().getItemModel(id);
        if (sprite == null || sprite.getClass() != CuboidItemModelWrapper.class) return null;
        for (var face : ((StaticModelAccess) sprite).dust$quads().solid()) {
            if (face.direction() != Direction.NORTH) continue;
            var corners = new Vector3fc[4];
            for (int i = 0; i < 4; i++) {
                var v = face.position(i);
                if ((v.x() != 0 && v.x() != 1) || (v.y() != 0 && v.y() != 1)
                        || !(v.z() > 0.46f && v.z() < 0.48f) || v.z() != face.position0().z()
                        || corners[corner(face, i)] != null) return null;
                corners[corner(face, i)] = v;
            }
            positions = corners;
            return positions;
        }
        return null;
    }
}
