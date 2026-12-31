package com.oz_coden.dust.fabric.client;

import com.mojang.brigadier.builder.LiteralArgumentBuilder;
import com.oz_coden.dust.client.BatchPlan.Mode;
import com.oz_coden.dust.client.GearPolicy;
import com.oz_coden.dust.client.GearPolicy.Display;
import com.oz_coden.dust.client.GearPolicy.Part;
import com.oz_coden.dust.client.GearPolicy.Subject;
import java.util.Locale;
import net.fabricmc.fabric.api.client.command.v2.ClientCommands;
import net.fabricmc.fabric.api.client.command.v2.FabricClientCommandSource;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.entity.state.ArmorStandRenderState;
import net.minecraft.client.renderer.entity.state.AvatarRenderState;
import net.minecraft.client.renderer.entity.state.HumanoidRenderState;
import net.minecraft.client.renderer.state.level.LevelRenderState;
import net.minecraft.core.component.DataComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

final class GearDisplay {
    static final GearPolicy POLICY = new GearPolicy();

    private GearDisplay() {}

    static LiteralArgumentBuilder<FabricClientCommandSource> commands() {
        var root = ClientCommands.literal("gear");
        root.then(ClientCommands.literal("reset").executes(c -> {
            POLICY.reset();
            c.getSource().sendFeedback(Component.literal("Dust | gear reset"));
            return 1;
        }));
        for (var subject : Subject.values()) {
            var target = ClientCommands.literal(subject.name().toLowerCase(Locale.ROOT));
            for (var part : Part.values()) {
                var layer = ClientCommands.literal(part.name().toLowerCase(Locale.ROOT));
                for (var display : Display.values()) {
                    layer.then(ClientCommands.literal(display.name().toLowerCase(Locale.ROOT)).executes(c -> {
                        POLICY.set(subject, part, display);
                        c.getSource().sendFeedback(Component.literal("Dust | " + subject + " " + part + " " + display));
                        return 1;
                    }));
                }
                target.then(layer);
            }
            root.then(target);
        }
        return root;
    }

    static void world(LevelRenderState level) {
        var player = Minecraft.getInstance().player;
        if (player == null || !POLICY.active()) return;
        for (var state : level.entityRenderStates) {
            if (!(state instanceof HumanoidRenderState human)) continue;
            Subject subject;
            if (human instanceof AvatarRenderState avatar) {
                subject = avatar.id == player.getId() ? Subject.SELF : Subject.OTHERS;
            } else subject = human instanceof ArmorStandRenderState ? Subject.STANDS : Subject.MOBS;
            apply(human, POLICY.mask(subject, level.cameraRenderState.pos.distanceToSqr(human.x, human.y, human.z)));
        }
    }

    static void fixture(HumanoidRenderState state, Mode mode) {
        int mask = switch (mode) {
            case NO_ARMOR -> GearPolicy.bit(Part.ARMOR);
            case NO_TRIM -> GearPolicy.bit(Part.TRIM);
            case NO_GLINT -> GearPolicy.bit(Part.GLINT);
            case NO_HANDS -> GearPolicy.bit(Part.HANDS);
            case NO_WINGS -> GearPolicy.bit(Part.WINGS);
            case BARE -> GearPolicy.bit(Part.ARMOR) | GearPolicy.bit(Part.HANDS);
            default -> 0;
        };
        apply(state, mask);
    }

    /** Check one detached stand during warm-up to catch missing layers or an unsupported renderer. */
    static void verify(HumanoidRenderState state, Mode mode) {
        boolean armor = mode != Mode.NO_ARMOR && mode != Mode.BARE;
        boolean hands = mode != Mode.NO_HANDS && mode != Mode.BARE;
        boolean wings = mode == Mode.WINGS || mode == Mode.NO_WINGS;
        if (state.rightHandItemState.isEmpty() == hands || state.leftHandItemState.isEmpty() == hands
                || state.headEquipment.isEmpty() == armor || state.legsEquipment.isEmpty() == armor
                || state.feetEquipment.isEmpty() == armor
                || state.chestEquipment.isEmpty() != (!armor || mode == Mode.NO_WINGS)
                || (wings && state.chestEquipment.is(Items.ELYTRA) != (mode == Mode.WINGS))
                || (armor && (state.headEquipment.hasFoil() != (mode != Mode.NO_GLINT)
                        || state.headEquipment.has(DataComponents.TRIM) != (mode != Mode.NO_TRIM)))) {
            throw new IllegalStateException("Unexpected equipment render state for " + mode);
        }
    }

    // Replace only extracted render data. A stack can be shared with inventory or another layer.
    private static void apply(HumanoidRenderState human, int mask) {
        if (mask == 0) return;
        if ((mask & GearPolicy.bit(Part.HANDS)) != 0) {
            human.rightHandItemState.clear();
            human.leftHandItemState.clear();
            if (human instanceof AvatarRenderState avatar) avatar.heldOnHead.clear();
        }
        if (mask == GearPolicy.bit(Part.HANDS)) return;
        human.headEquipment = filter(human.headEquipment, mask);
        human.chestEquipment = filter(human.chestEquipment, mask);
        human.legsEquipment = filter(human.legsEquipment, mask);
        human.feetEquipment = filter(human.feetEquipment, mask);
    }

    private static ItemStack filter(ItemStack stack, int mask) {
        if (stack == null || stack.isEmpty()) return stack;
        if ((mask & GearPolicy.bit(stack.is(Items.ELYTRA) ? Part.WINGS : Part.ARMOR)) != 0) return ItemStack.EMPTY;
        boolean glint = (mask & GearPolicy.bit(Part.GLINT)) != 0 && stack.hasFoil();
        boolean trim = (mask & GearPolicy.bit(Part.TRIM)) != 0 && stack.has(DataComponents.TRIM);
        if (!glint && !trim) return stack;
        ItemStack copy = stack.copy();
        if (glint) copy.set(DataComponents.ENCHANTMENT_GLINT_OVERRIDE, false);
        if (trim) copy.remove(DataComponents.TRIM);
        return copy;
    }
}
