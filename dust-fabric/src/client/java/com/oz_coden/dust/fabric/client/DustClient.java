package com.oz_coden.dust.fabric.client;

import com.oz_coden.dust.client.BatchPlan;
import com.oz_coden.dust.fabric.PeerChannel;
import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.command.v2.ClientCommandRegistrationCallback;
import net.fabricmc.fabric.api.client.command.v2.ClientCommands;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayConnectionEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.minecraft.client.renderer.blockentity.state.SignRenderState;
import net.minecraft.client.renderer.entity.state.ItemFrameRenderState;
import net.minecraft.client.renderer.state.GameRenderState;
import net.minecraft.client.renderer.state.level.LevelRenderState;
import net.minecraft.network.chat.Component;
import net.minecraft.world.level.block.entity.SignText;

public final class DustClient implements ClientModInitializer {
    private static BatchRun run;
    private static boolean reduced;

    @Override
    public void onInitializeClient() {
        PeerChannel.registerType();
        ClientPlayConnectionEvents.DISCONNECT.register((handler, client) -> {
            run = null;
            reduced = false;
        });
        ClientCommandRegistrationCallback.EVENT.register((dispatcher, context) -> {
            dispatcher.register(ClientCommands.literal("dustclient").executes(c -> {
                boolean peer = ClientPlayNetworking.canSend(PeerChannel.TYPE);
                c.getSource().sendFeedback(Component.literal("Dust | server peer_v1=" + peer + " | far detail reduction=" + reduced));
                return 1;
            }).then(ClientCommands.literal("reduce").executes(c -> {
                reduced = true;
                c.getSource().sendFeedback(Component.literal("Dust | hiding non-map frame contents and sign text beyond 16 blocks"));
                return 1;
            })).then(ClientCommands.literal("full").executes(c -> {
                reduced = false;
                c.getSource().sendFeedback(Component.literal("Dust | full detail"));
                return 1;
            })));
            dispatcher.register(ClientCommands.literal("dustbatch4").executes(c -> {
                var source = c.getSource();
                if (run != null || !source.getClient().hasSingleplayerServer()) {
                    source.sendError(Component.literal("Dust | requires singleplayer with no active batch"));
                    return 0;
                }
                run = new BatchRun(source);
                source.sendFeedback(Component.literal("Dust | Batch 4 started. Keep still. /dustbatch4 stop to cancel."));
                return 1;
            }).then(ClientCommands.literal("stop").executes(c -> {
                run = null;
                c.getSource().sendFeedback(Component.literal("Dust | Batch 4 stopped"));
                return 1;
            })));
        });
    }

    public static boolean active() { return reduced || run != null; }

    public static void extract(GameRenderState state) {
        if (!state.shouldRenderLevel) return;
        var level = state.levelRenderState;
        if (run == null) {
            reduceDetails(level, 0, 0);
            return;
        }
        try {
            if (run.frame(level)) run = null;
        } catch (RuntimeException | java.io.IOException failure) {
            var failed = run;
            run = null;
            System.getLogger("Dust").log(System.Logger.Level.ERROR, "Batch 4 stopped", failure);
            failed.message("Stopped. " + failure.getMessage());
        }
    }

    // Only change the extracted snapshot. Never edit a level, inventory, map or block entity.
    static void reduceDetails(LevelRenderState level, int entities, int blocks) {
        var camera = level.cameraRenderState.pos;
        for (int i = entities; i < level.entityRenderStates.size(); i++) {
            if (level.entityRenderStates.get(i) instanceof ItemFrameRenderState frame
                    && BatchPlan.reduce(true, frame.mapId != null, camera.distanceToSqr(frame.x, frame.y, frame.z))) {
                frame.item.clear();
            }
        }
        for (int i = blocks; i < level.blockEntityRenderStates.size(); i++) {
            if (level.blockEntityRenderStates.get(i) instanceof SignRenderState sign
                    && BatchPlan.reduce(true, false, sign.blockPos.distToCenterSqr(camera))) {
                sign.frontText = SignText.EMPTY;
                sign.backText = SignText.EMPTY;
            }
        }
    }
}
