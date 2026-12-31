package com.oz_coden.dust.fabric.client;

import com.mojang.math.Transformation;
import com.mojang.serialization.JavaOps;
import com.oz_coden.dust.client.BatchPlan.Mode;
import com.oz_coden.dust.client.WallProjection;
import java.util.List;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.state.level.LevelRenderState;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.entity.Display;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.Vec3;

/** A detached stone display. Only the known fixture, never level geometry, is a culling input. */
final class ScreenWall {
    private final Display.BlockDisplay screen;
    private final Vec3 center;
    private final BlockPos anchor;
    private final Direction right;
    private final Direction forward;
    private final boolean half;
    private final boolean filter;
    private final boolean[] hidden = new boolean[WallProjection.CELLS];

    ScreenWall(Minecraft mc, BlockPos origin, Direction look, Mode mode) {
        anchor = origin;
        half = mode.name().startsWith("SWEEP_") || mode == Mode.HALF || mode == Mode.HALF_EARLY || mode == Mode.HALF_SCAN || mode == Mode.HALF_CACHE
                || mode == Mode.HALF_AUTO || mode == Mode.HALF_REST || mode == Mode.HALF_GROUP
                || mode == Mode.HALF_PLANE || mode == Mode.HALF_SMART;
        filter = mode == Mode.HALF_EARLY || mode == Mode.WALL_EARLY || mode == Mode.WALL_LATE;
        forward = look;
        right = look.getClockWise();
        center = Vec3.atCenterOf(origin).add(-0.5 * right.getStepX(), -0.5, -0.5 * right.getStepZ());
        int left = -WallProjection.HALF_WIDTH;
        int end = half ? 0 : WallProjection.HALF_WIDTH;
        int bottom = -WallProjection.HALF_HEIGHT;
        int z = WallProjection.DEPTH;
        Vec3 a = center.add(left * right.getStepX() + z * look.getStepX(), bottom,
                left * right.getStepZ() + z * look.getStepZ());
        Vec3 b = center.add(end * right.getStepX() + (z + 1) * look.getStepX(), -bottom,
                end * right.getStepZ() + (z + 1) * look.getStepZ());
        // Decode the display's scale matrix once, outside the measured interval.
        var scale = Transformation.EXTENDED_CODEC.parse(JavaOps.INSTANCE, List.of(
                Math.abs(a.x - b.x), 0, 0, 0,
                0, b.y - a.y, 0, 0,
                0, 0, Math.abs(a.z - b.z), 0,
                0, 0, 0, 1)).getOrThrow();
        screen = new Display.BlockDisplay(EntityTypes.BLOCK_DISPLAY, mc.level) {
            private final RenderState fixed = new RenderState(GenericInterpolator.constant(scale),
                    BillboardConstraints.FIXED, NO_BRIGHTNESS_OVERRIDE, FloatInterpolator.constant(0),
                    FloatInterpolator.constant(0), -1);
            private final BlockRenderState stone = new BlockRenderState(Blocks.STONE.defaultBlockState());

            @Override public RenderState renderState() { return fixed; }
            @Override public BlockRenderState blockRenderState() { return stone; }
        };
        screen.setId(-1000);
        screen.setPos(Math.min(a.x, b.x), a.y, Math.min(a.z, b.z));
        screen.setOldPosAndRot();
    }

    void extract(Minecraft mc, LevelRenderState level) {
        level.entityRenderStates.add(mc.getEntityRenderDispatcher().extractEntity(screen, 1));
        if (!filter) return;
        var eye = level.cameraRenderState.pos.subtract(center);
        double x = eye.x * right.getStepX() + eye.z * right.getStepZ();
        double z = eye.x * forward.getStepX() + eye.z * forward.getStepZ();
        for (int i = 0; i < hidden.length; i++) {
            hidden[i] = WallProjection.covered(i, x, eye.y, z, half);
        }
    }

    // Centers of the test voxels lie on the front face of the displayed wall.
    boolean contains(int x, int y, int z) {
        int dx = x - anchor.getX(), dz = z - anchor.getZ();
        int along = dx * forward.getStepX() + dz * forward.getStepZ();
        int across = dx * right.getStepX() + dz * right.getStepZ();
        int up = y - anchor.getY();
        return along == WallProjection.DEPTH && across >= -WallProjection.HALF_WIDTH
                && across < (half ? 0 : WallProjection.HALF_WIDTH)
                && up >= -WallProjection.HALF_HEIGHT && up < WallProjection.HALF_HEIGHT;
    }

    boolean hidden(int cell) { return hidden[cell]; }
}
