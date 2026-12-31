package com.oz_coden.dust.fabric.client;

import com.oz_coden.dust.client.BatchPlan.Kind;
import com.oz_coden.dust.client.BatchPlan.Mode;
import com.oz_coden.dust.client.BatchPlan.Scene;
import com.oz_coden.dust.client.DetailPolicy.Outline;
import com.oz_coden.dust.client.DetailPolicy;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.blockentity.state.BlockEntityRenderState;
import net.minecraft.client.renderer.entity.state.EntityRenderState;
import net.minecraft.client.renderer.entity.state.ArmorStandRenderState;
import net.minecraft.client.renderer.entity.state.ItemFrameRenderState;
import net.minecraft.client.renderer.state.level.LevelRenderState;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.decoration.ArmorStand;
import net.minecraft.world.entity.decoration.GlowItemFrame;
import net.minecraft.world.entity.decoration.ItemFrame;
import net.minecraft.world.item.DyeColor;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.equipment.trim.ArmorTrim;
import net.minecraft.world.item.equipment.trim.TrimMaterials;
import net.minecraft.world.item.equipment.trim.TrimPatterns;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.ChestBlock;
import net.minecraft.world.level.block.WallSignBlock;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.ChestBlockEntity;
import net.minecraft.world.level.block.entity.SignBlockEntity;
import net.minecraft.world.level.block.entity.SignText;
import net.minecraft.world.level.block.entity.SignTextSlot;

/** Unregistered objects. Only their per-frame render snapshots reach the renderer. */
final class DisplayWall {
    private final List<Entity> entities = new ArrayList<>();
    private final List<BlockEntity> blocks = new ArrayList<>();

    private final ScreenWall screen;
    private final boolean maps;
    private final TrialGrid trial;
    private int submitted;
    private int borders, contents;
    int borders() { return borders; }
    int contents() { return contents; }
    private int prepared;
    private boolean verifiedGear;
    private final Direction sweep;
    private int step;
    private List<EntityRenderState> snapshots;
    private List<BlockEntityRenderState> blockSnapshots;

    DisplayWall(Minecraft mc, BlockPos origin, Direction look, Scene scene, ItemStack map) {
        Kind kind = scene.kind();
        sweep = scene.mode().name().startsWith("SWEEP_") ? look.getClockWise() : null;
        maps = kind == Kind.MAP;
        screen = switch (scene.mode()) {
            case SWEEP_SCAN, SWEEP_CACHE, SWEEP_PLANE, HALF, HALF_EARLY, WALL, WALL_LATE, WALL_EARLY, HALF_SCAN, HALF_CACHE,
                    HALF_AUTO, WALL_AUTO, HALF_REST, HALF_GROUP, WALL_REST, WALL_GROUP,
                    HALF_PLANE, HALF_SMART, WALL_PLANE, WALL_SMART,
                    WALL_SCAN, WALL_CACHE, LEAF_CLEAR, LEAF_OPAQUE -> new ScreenWall(mc, origin, look, scene.mode());
            default -> null;
        };
        trial = switch (scene.mode()) {
            case SWEEP_SCAN, SWEEP_CACHE, SWEEP_PLANE, OPEN_PLANE, OPEN_SMART, OPEN_REST, OPEN_GROUP, OPEN_SCAN, OPEN_CACHE, HALF_SCAN, HALF_CACHE,
                    OPEN_AUTO, HALF_AUTO, WALL_AUTO, HALF_REST, HALF_GROUP, WALL_REST, WALL_GROUP,
                    HALF_PLANE, HALF_SMART, WALL_PLANE, WALL_SMART,
                    WALL_SCAN, WALL_CACHE, LEAF_CLEAR, LEAF_OPAQUE ->
                    new TrialGrid(mc, screen, scene.mode());
            default -> null;
        };
        if (kind == Kind.BASELINE) return;
        Direction face = look.getOpposite();
        boolean stand = kind == Kind.STAND || kind == Kind.EQUIPPED;
        for (int i = 0; i < (stand ? 30 : 60); i++) {
            var pos = origin.relative(look, scene.distance()).relative(look.getClockWise(), i % 10 - 5)
                    .above((i / 10) * (stand ? 2 : 1) - 3);
            switch (kind) {
                case CHEST -> blocks.add(new ChestBlockEntity(pos,
                        Blocks.CHEST.defaultBlockState().setValue(ChestBlock.FACING, face)));
                case TEXT, GLOW_TEXT, BLANK_SIGN -> {
                    List<Component> lines = List.of(Component.literal("Dust " + i), Component.literal("123456789"),
                            Component.literal("Storage"), Component.literal("Oak planks"));
                    var text = kind == Kind.BLANK_SIGN ? SignText.EMPTY
                            : new SignText(lines, lines, DyeColor.WHITE, kind == Kind.GLOW_TEXT);
                    // setText would notify the level. Supply immutable fixture text directly.
                    blocks.add(new SignBlockEntity(pos,
                            Blocks.OAK_WALL_SIGN.defaultBlockState().setValue(WallSignBlock.FACING, face)) {
                        @Override
                        public SignText getText(SignTextSlot slot) {
                            return slot == SignTextSlot.FRONT ? text : SignText.EMPTY;
                        }
                    });
                }
                case STAND, EQUIPPED -> {
                    var armor = new ArmorStand(mc.level, pos.getX() + 0.5, pos.getY(), pos.getZ() + 0.5);
                    armor.setSilent(true);
                    armor.setYRot(face.toYRot());
                    armor.yBodyRot = armor.getYRot();
                    if (kind == Kind.EQUIPPED) {
                        armor.setItemSlot(EquipmentSlot.HEAD, new ItemStack(Items.DIAMOND_HELMET));
                        armor.setItemSlot(EquipmentSlot.CHEST, new ItemStack(Items.DIAMOND_CHESTPLATE));
                        armor.setItemSlot(EquipmentSlot.LEGS, new ItemStack(Items.DIAMOND_LEGGINGS));
                        armor.setItemSlot(EquipmentSlot.FEET, new ItemStack(Items.DIAMOND_BOOTS));
                    }
                    if (kind == Kind.EQUIPPED && scene.mode() != Mode.STANDARD) {
                        var registries = mc.level.registryAccess();
                        var trim = new ArmorTrim(registries.lookupOrThrow(Registries.TRIM_MATERIAL)
                                .getOrThrow(TrimMaterials.GOLD), registries.lookupOrThrow(Registries.TRIM_PATTERN)
                                .getOrThrow(TrimPatterns.SENTRY));
                        for (var slot : List.of(EquipmentSlot.HEAD, EquipmentSlot.CHEST, EquipmentSlot.LEGS, EquipmentSlot.FEET)) {
                            var piece = armor.getItemBySlot(slot);
                            piece.set(DataComponents.TRIM, trim);
                            piece.set(DataComponents.ENCHANTMENT_GLINT_OVERRIDE, true);
                        }
                        armor.setShowArms(true);
                        armor.setItemSlot(EquipmentSlot.MAINHAND, new ItemStack(Items.DIAMOND_SWORD));
                        armor.setItemSlot(EquipmentSlot.OFFHAND, new ItemStack(Items.SHIELD));
                        if (scene.mode() == Mode.WINGS || scene.mode() == Mode.NO_WINGS) {
                            armor.setItemSlot(EquipmentSlot.CHEST, new ItemStack(Items.ELYTRA));
                        }
                    }
                    entities.add(armor);
                }
                default -> {
                    if (kind == Kind.STORAGE) {
                        blocks.add(new ChestBlockEntity(pos.relative(look),
                                Blocks.CHEST.defaultBlockState().setValue(ChestBlock.FACING, face)));
                    }
                    var frame = kind == Kind.GLOW_ITEM ? new GlowItemFrame(mc.level, pos, face)
                            : new ItemFrame(mc.level, pos, face);
                    frame.setSilent(true);
                    if (kind == Kind.MAP) frame.setItem(map.copy(), false);
                    else if (kind != Kind.EMPTY_FRAME) {
                        frame.setItem(new ItemStack(kind == Kind.BLOCK ? Items.CRAFTING_TABLE : Items.DIAMOND), false);
                    }
                    entities.add(frame);
                }
            }
        }
        // The item renderer requires a nonzero seed ID even for detached objects.
        int id = -1;
        for (var entity : entities) {
            entity.setId(id--);
            entity.setOldPosAndRot();
        }
        for (var block : blocks) block.setLevel(mc.level);
    }

    TrialGrid trial() { return trial; }

    int size() { return blocks.size() + entities.size(); }

    int prepared() { return prepared; }
    int submitted() { return submitted; }

    void extract(Minecraft mc, LevelRenderState level, Mode mode) {
        int firstEntity = level.entityRenderStates.size();
        int firstBlock = level.blockEntityRenderStates.size();
        borders = contents = 0;
        prepared = 0;
        submitted = 0;
        if (screen != null) screen.extract(mc, level);
        // Only detached, immutable fixtures within this three-second scene can reuse state.
        if (snapshots != null) {
            level.entityRenderStates.addAll(snapshots);
            level.blockEntityRenderStates.addAll(blockSnapshots);
            submitted = size();
            return;
        }
        if (trial != null) {
            var eye = level.cameraRenderState.pos;
            if (sweep != null) {
                double offset = (Math.abs((step++ & 63) - 32) - 16) / 8.0;
                eye = eye.add(offset * sweep.getStepX(), 0, offset * sweep.getStepZ());
            }
            trial.begin(eye);
        }
        boolean late = mode == Mode.WALL_LATE;
        for (int i = 0; i < entities.size(); i++) {
            boolean hidden = trial == null ? screen != null && screen.hidden(i)
                    : !trial.test.sleeping() && WorldOcclusion.frame(trial.test, trial, entities.get(i));
            // Virtual visibility is measured but never applied to the real camera.
            if (sweep != null) hidden = false;
            if (hidden && !late) continue;
            var state = mc.getEntityRenderDispatcher().extractEntity(entities.get(i), 1.0f);
            if (state instanceof ArmorStandRenderState stand && mode != Mode.STANDARD) {
                GearDisplay.fixture(stand, mode);
                if (!verifiedGear) {
                    GearDisplay.verify(stand, mode);
                    verifiedGear = true;
                }
            }
            if (state instanceof ItemFrameRenderState display) {
                if (!display.frameModel.isEmpty()) borders++;
                if (!display.item.isEmpty() || display.mapId != null) contents++;
            }
            if (maps && (!(state instanceof ItemFrameRenderState frame) || frame.mapId == null)) {
                throw new IllegalStateException("Map data unavailable");
            }
            prepared++;
            if (!hidden) {
                level.entityRenderStates.add(state);
                submitted++;
            }
        }
        for (int i = 0; i < blocks.size(); i++) {
            boolean hidden = trial == null ? screen != null && screen.hidden(i)
                    : !trial.test.sleeping() && WorldOcclusion.block(trial.test, trial, blocks.get(i).getBlockPos());
            // Virtual visibility is measured but never applied to the real camera.
            if (sweep != null) hidden = false;
            if (hidden && !late) continue;
            var state = mc.getBlockEntityRenderDispatcher().tryExtractRenderState(blocks.get(i), 1.0f, null, false);
            if (state == null) throw new IllegalStateException("Block renderer unavailable");
            prepared++;
            if (!hidden) {
                level.blockEntityRenderStates.add(state);
                submitted++;
            }
        }
        if (mode == Mode.SNAPSHOT) {
            snapshots = List.copyOf(level.entityRenderStates.subList(firstEntity, level.entityRenderStates.size()));
            blockSnapshots = List.copyOf(level.blockEntityRenderStates.subList(firstBlock, level.blockEntityRenderStates.size()));
        }
        if (mode == Mode.REDUCED) {
            // Retain the original post-extraction comparison even when gameplay uses the early path.
            var camera = level.cameraRenderState.pos;
            for (int i = firstEntity; i < level.entityRenderStates.size(); i++) {
                if (level.entityRenderStates.get(i) instanceof ItemFrameRenderState frame
                        && DetailPolicy.hide(frame.mapId != null, camera.distanceToSqr(frame.x, frame.y, frame.z))) {
                    frame.item.clear();
                }
            }
            DustClient.applySigns(level, firstBlock, true, Outline.VANILLA);
        } else if (mode == Mode.AUTO_TEXT) {
            DustClient.applySigns(level, firstBlock, false, Outline.AUTO);
        } else if (mode == Mode.PLAIN || mode == Mode.SHADOW) {
            DustClient.applySigns(level, firstBlock, false, mode == Mode.PLAIN ? Outline.PLAIN : Outline.SHADOW);
        }
    }
}
