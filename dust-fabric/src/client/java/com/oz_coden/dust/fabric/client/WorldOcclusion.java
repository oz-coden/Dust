package com.oz_coden.dust.fabric.client;

import com.oz_coden.dust.client.Occlusion;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.block.ModelBlockRenderer;
import net.minecraft.core.BlockPos;
import net.minecraft.util.Util;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.decoration.GlowItemFrame;
import net.minecraft.world.entity.decoration.ItemFrame;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.ChestBlock;
import net.minecraft.world.level.block.RenderShape;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.ChestBlockEntity;
import net.minecraft.world.level.block.entity.SignBlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.ChestType;
import net.minecraft.world.phys.Vec3;

/** Client-thread view, used only while extracting the current world. */
public final class WorldOcclusion implements Occlusion.Grid {
    enum Mode {
        OFF(false, false, false), ON(false, false, false), LEAVES(true, false, false),
        REST(false, true, false), REST_LEAVES(true, true, false),
        GROUP(false, false, true), GROUP_LEAVES(true, false, true),
        AUTO(false, true, true), AUTO_LEAVES(true, true, true);

        final boolean leaves, rest, groups;

        Mode(boolean leaves, boolean rest, boolean groups) {
            this.leaves = leaves;
            this.rest = rest;
            this.groups = groups;
        }

        static Mode of(com.oz_coden.dust.client.ClientPolicy policy) {
            if (!policy.occlusion()) return OFF;
            for (var mode : values()) {
                if (mode != OFF && mode.leaves == policy.leaves() && mode.rest == policy.rest()
                        && mode.groups == policy.groups()) return mode;
            }
            throw new IllegalArgumentException("Invalid visibility mode");
        }
    }
    private final Occlusion test = new Occlusion();
    private final BlockPos.MutableBlockPos cursor = new BlockPos.MutableBlockPos();
    private ClientLevel level;
    private boolean leaves;
    private long fade;

    void begin(ClientLevel world, Vec3 eye, Mode mode, boolean cache) {
        level = world;
        var options = Minecraft.getInstance().options;
        leaves = mode.leaves && !options.cutoutLeaves().get();
        fade = Util.toMillis(options.chunkSectionFadeInTime().get());
        test.begin(eye.x, eye.y, eye.z, cache, mode.rest, false, mode.groups);
    }

    void end() { level = null; }

    Occlusion counters() { return test; }

    String stats() {
        return " | skipped=" + test.hidden() + "/" + test.tested() + " | reads=" + test.reads()
                + " | hits=" + test.hits() + " | planes=" + test.reused()
                + " | grouped=" + test.groupHits() + " | resting=" + test.sleeping() + " | opaque leaves=" + leaves;
    }

    @Override
    public boolean opaque(int x, int y, int z) {
        cursor.set(x, y, z);
        if (!level.getChunkSource().hasChunk(x >> 4, z >> 4)) return false;
        BlockState state = level.getBlockState(cursor);
        return blocker(state, leaves) && Minecraft.getInstance().levelRenderer.isSectionCompiledAndVisible(cursor, fade);
    }

    static boolean blocker(BlockState state, boolean leaves) {
        if (state.isAir() || state.getRenderShape() != RenderShape.MODEL) return false;
        if (leaves && ModelBlockRenderer.forceOpaque(false, state)) return true;
        return state.isSolidRender() && !state.hasBlockEntity();
    }

    public boolean hide(Entity entity) {
        if (entity.getClass() != ItemFrame.class && entity.getClass() != GlowItemFrame.class) return false;
        if (entity.level() != level || entity.isCurrentlyGlowing() || entity.hasCustomName()
                || entity.isPassenger() || entity.isVehicle() || entity.tickCount == 0
                || entity.xOld != entity.getX() || entity.yOld != entity.getY() || entity.zOld != entity.getZ()
                || Minecraft.getInstance().shouldEntityAppearGlowing(entity)) return false;
        return frame(test, this, entity);
    }

    public boolean hide(BlockEntity block) {
        if (block.getLevel() != level) return false;
        var state = block.getBlockState();
        if (block.getClass() == ChestBlockEntity.class) {
            if (!state.is(Blocks.CHEST) || state.getValue(ChestBlock.TYPE) != ChestType.SINGLE) return false;
        } else if (block.getClass() != SignBlockEntity.class) {
            return false;
        }
        return block(test, this, block.getBlockPos());
    }

    static boolean frame(Occlusion test, Occlusion.Grid grid, Entity frame) {
        return test.covered(grid, frame.getX(), frame.getY(), frame.getZ(), 0.85);
    }

    static boolean block(Occlusion test, Occlusion.Grid grid, BlockPos p) {
        return test.covered(grid, p.getX() + 0.5, p.getY() + 0.5, p.getZ() + 0.5, 1.0);
    }
}
