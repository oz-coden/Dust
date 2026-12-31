package com.oz_coden.dust.fabric.client;

import com.oz_coden.dust.client.ClientPolicy;
import com.oz_coden.dust.client.DetailPolicy;
import com.oz_coden.dust.client.DetailPolicy.Outline;
import com.oz_coden.dust.client.DetailPolicy.Frame;
import com.oz_coden.dust.fabric.PeerChannel;
import java.util.Locale;
import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.command.v2.ClientCommandRegistrationCallback;
import net.fabricmc.fabric.api.client.command.v2.ClientCommands;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayConnectionEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.minecraft.client.Camera;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.blockentity.state.SignRenderState;
import net.minecraft.client.renderer.state.GameRenderState;
import net.minecraft.client.renderer.state.level.LevelRenderState;
import net.minecraft.network.chat.Component;
import net.minecraft.world.level.block.entity.SignText;

public final class DustClient implements ClientModInitializer {
    private static BatchRun run;
    private static LiveBatch live;
    private static boolean reduced, framesReduced, cacheFrames, hideBorder, cacheBorder;
    private static Frame detail = Frame.VANILLA;
    private static Outline outline = Outline.VANILLA;

    private static WorldOcclusion.Mode occlusion = WorldOcclusion.Mode.OFF;
    private static final WorldOcclusion VIEW = new WorldOcclusion();

    public static WorldOcclusion beginView(Camera camera) {
        if (live != null) return live.begin(camera, VIEW);
        if (run != null || occlusion == WorldOcclusion.Mode.OFF) return null;
        var mc = Minecraft.getInstance();
        if (mc.level == null || mc.player == null || camera.entity() != mc.player || mc.player.isSpectator()) return null;
        VIEW.begin(mc.level, camera.position(), occlusion, true);
        return VIEW.counters().sleeping() ? null : VIEW;
    }

    public static void endView() {
        if (live != null) live.end();
        VIEW.end();
    }

    private static ClientPolicy currentPolicy() {
        return new ClientPolicy(framesReduced, cacheFrames, hideBorder, cacheBorder, detail, reduced, outline,
                occlusion != WorldOcclusion.Mode.OFF, occlusion.leaves, occlusion.rest, occlusion.groups,
                GearDisplay.POLICY.copy());
    }

    private static void apply(ClientPolicy policy) {
        occlusion = WorldOcclusion.Mode.of(policy);
        framesReduced = policy.frames();
        cacheFrames = policy.cacheFrames();
        hideBorder = policy.hideBorder();
        cacheBorder = policy.cacheBorder();
        detail = policy.frameDetail();
        reduced = policy.signs();
        outline = policy.outline();
        GearDisplay.POLICY = policy.gear();
    }

    private static boolean loadSettings(java.util.function.Consumer<Component> feedback) {
        var path = net.fabricmc.loader.api.FabricLoader.getInstance().getConfigDir().resolve("dust-client.yml");
        try {
            var policy = ClientPolicy.parse(java.nio.file.Files.notExists(path)
                    ? java.util.List.of() : java.nio.file.Files.readAllLines(path));
            apply(policy);
            return true;
        } catch (java.io.IOException | IllegalArgumentException error) {
            feedback.accept(Component.literal("Dust | dust-client.yml: " + error.getMessage()));
            return false;
        }
    }

    @Override
    public void onInitializeClient() {
        PeerChannel.registerType();
        TerrainReceiver.register();
        ClientPlayConnectionEvents.JOIN.register((handler, sender, client) ->
                loadSettings(message -> System.getLogger("Dust").log(System.Logger.Level.ERROR, message.getString())));
        ClientPlayConnectionEvents.DISCONNECT.register((handler, client) -> {
            run = null;
            live = null;
            VIEW.end();
            occlusion = WorldOcclusion.Mode.OFF;
            GearDisplay.POLICY.reset();
            reduced = framesReduced = cacheFrames = hideBorder = cacheBorder = false;
            detail = Frame.VANILLA;
            outline = Outline.VANILLA;
        });
        ClientCommandRegistrationCallback.EVENT.register((dispatcher, context) -> {
            var frames = ClientCommands.literal("frames");
            for (var mode : Frame.values()) {
                String name = mode.name().toLowerCase(Locale.ROOT);
                frames.then(ClientCommands.literal(name).executes(c -> {
                    detail = mode;
                    c.getSource().sendFeedback(Component.literal("Dust | frame detail=" + name));
                    return 1;
                }));
            }
            var border = ClientCommands.literal("border");
            for (String choice : new String[]{"hide", "show"}) {
                border.then(ClientCommands.literal(choice).executes(c -> {
                    hideBorder = choice.equals("hide");
                    c.getSource().sendFeedback(Component.literal("Dust | always hide filled frame borders=" + hideBorder));
                    return 1;
                }));
            }
            var borderCache = ClientCommands.literal("borderCache");
            for (String choice : new String[]{"on", "off"}) {
                borderCache.then(ClientCommands.literal(choice).executes(c -> {
                    cacheBorder = choice.equals("on");
                    c.getSource().sendFeedback(Component.literal("Dust | border cache=" + cacheBorder));
                    return 1;
                }));
            }
            var culling = ClientCommands.literal("occlusion");
            for (var mode : WorldOcclusion.Mode.values()) {
                String name = mode.name().toLowerCase(Locale.ROOT);
                culling.then(ClientCommands.literal(name).executes(c -> {
                    occlusion = mode;
                    c.getSource().sendFeedback(Component.literal("Dust | occlusion=" + name
                            + (mode.leaves ? " (requires opaque leaves)" : "")));
                    return 1;
                }));
            }
            var signs = ClientCommands.literal("signs");
            for (var mode : Outline.values()) {
                String name = mode.name().toLowerCase(Locale.ROOT);
                signs.then(ClientCommands.literal(name).executes(c -> {
                    outline = mode;
                    c.getSource().sendFeedback(Component.literal("Dust | sign outlines=" + name));
                    return 1;
                }));
            }
            dispatcher.register(ClientCommands.literal("dustclient").executes(c -> {
                boolean peer = ClientPlayNetworking.canSend(PeerChannel.TYPE);
                c.getSource().sendFeedback(Component.literal("Dust | server peer_v1=" + peer
                        + " | frames reduced=" + framesReduced + " | detail=" + detail
                        + " | hide filled borders=" + hideBorder + " | model cache=" + cacheFrames
                        + " | border cache=" + cacheBorder
                        + " | signs reduced=" + reduced + " | sign outlines=" + outline
                        + " | occlusion=" + occlusion + (occlusion == WorldOcclusion.Mode.OFF ? "" : VIEW.stats())));
                return 1;
            }).then(ClientCommands.literal("gui").executes(c -> {
                if (run != null || live != null) {
                    c.getSource().sendError(Component.literal("Dust | stop the active benchmark first"));
                    return 0;
                }
                var client = c.getSource().getClient();
                var connection = client.getConnection();
                client.schedule(() -> {
                    if (client.getConnection() == connection && client.level != null && run == null && live == null) {
                        client.gui.setScreen(new DustOptionsScreen(currentPolicy(), DustClient::apply));
                    }
                });
                return 1;
            })).then(ClientCommands.literal("reload").executes(c -> {
                if (!loadSettings(c.getSource()::sendError)) return 0;
                c.getSource().sendFeedback(Component.literal("Dust | client settings reloaded"));
                return 1;
            })).then(GearDisplay.commands()).then(signs).then(frames).then(border).then(borderCache).then(culling)
                    .then(ClientCommands.literal("reduce").executes(c -> {
                reduced = framesReduced = true;
                c.getSource().sendFeedback(Component.literal(hideBorder
                        ? "Dust | hiding sign text beyond 16 blocks, keeping frame contents"
                        : "Dust | hiding non-map frame contents and sign text beyond 16 blocks"));
                return 1;
            })).then(ClientCommands.literal("full").executes(c -> {
                occlusion = WorldOcclusion.Mode.OFF;
                GearDisplay.POLICY.reset();
                reduced = framesReduced = cacheFrames = hideBorder = cacheBorder = false;
                detail = Frame.VANILLA;
                outline = Outline.VANILLA;
                c.getSource().sendFeedback(Component.literal("Dust | full detail"));
                return 1;
            })));
            for (int number : new int[]{4, 5, 6, 7, 8, 9, 10, 11, 12, 13, 14, 15}) {
                String command = "dustbatch" + number;
                var batch = ClientCommands.literal(command);
                if (number == 7) batch.then(ClientCommands.literal("live").executes(c -> {
                    var source = c.getSource();
                    if (run != null || live != null || !source.getClient().hasSingleplayerServer()) {
                        source.sendError(Component.literal("Dust | requires singleplayer with no active batch"));
                        return 0;
                    }
                    live = new LiveBatch(source);
                    source.sendFeedback(Component.literal("Dust | Batch 7 live started. Keep still for 24 s."));
                    return 1;
                }));
                dispatcher.register(batch.executes(c -> {
                    var source = c.getSource();
                    if (run != null || live != null || !source.getClient().hasSingleplayerServer()) {
                        source.sendError(Component.literal("Dust | requires singleplayer with no active batch"));
                        return 0;
                    }
                    run = new BatchRun(source, number);
                    String detail = number >= 6 && number <= 7 ? (run.hasMap() ? " (with map)" : " (no map)") : "";
                    run.message("Batch " + number + detail + " started. Keep still. /" + command + " stop to cancel.");
                    return 1;
                }).then(ClientCommands.literal("stop").executes(c -> {
                    if (number == 7 && live != null) live = null;
                    else if (run == null || run.number() != number) return 0;
                    run = null;
                    c.getSource().sendFeedback(Component.literal("Dust | Batch " + number + " stopped"));
                    return 1;
                })));
            }
        });
    }

    public static boolean active() { return reduced || GearDisplay.POLICY.active() || outline != Outline.VANILLA || run != null || live != null; }

    public static Frame frameDetail() {
        return live != null ? Frame.VANILLA : run == null ? detail : run.frameDetail();
    }

    public static void flattened() {
        if (run != null) run.flattened();
    }

    public static boolean hideBorder() { return live == null && (run == null ? hideBorder : run.hideBorder()); }

    public static boolean cacheBorder() { return live == null && (run == null ? cacheBorder : run.cacheBorder()); }

    public static void borderHit() {
        if (run != null) run.borderHit();
    }

    public static boolean cacheFrames() { return live == null && (run == null ? cacheFrames : run.cacheModels()); }

    public static void modelHit() {
        if (run != null) run.modelHit();
    }

    public static boolean skipDistantModels() { return live == null && (run == null ? framesReduced : run.skipModels()); }

    public static void extract(GameRenderState state) {
        if (!state.shouldRenderLevel) return;
        if (live != null) {
            var camera = state.levelRenderState.cameraRenderState;
            try {
                if (live.finishFrame(VIEW, camera.pos, camera.yRot, camera.xRot)) live = null;
            } catch (RuntimeException | java.io.IOException failure) {
                var failed = live;
                live = null;
                failed.stop(failure.getMessage());
            }
            return;
        }
        if (run == null) {
            GearDisplay.world(state.levelRenderState);
            if (reduced || outline != Outline.VANILLA) applySigns(state.levelRenderState, 0, reduced, outline);
            return;
        }
        try {
            if (run.frame(state.levelRenderState)) run = null;
        } catch (RuntimeException | java.io.IOException failure) {
            var failed = run;
            run = null;
            System.getLogger("Dust").log(System.Logger.Level.ERROR, "Batch stopped", failure);
            failed.message("Stopped. " + failure.getMessage());
        }
    }

    // Only change the extracted snapshot. Black glowing text has its own outline path in Minecraft.
    static void applySigns(LevelRenderState level, int first, boolean hideFar, Outline choice) {
        var camera = level.cameraRenderState.pos;
        var player = Minecraft.getInstance().player;
        boolean scoping = player != null && player.isScoping();
        for (int i = first; i < level.blockEntityRenderStates.size(); i++) {
            if (!(level.blockEntityRenderStates.get(i) instanceof SignRenderState sign)) continue;
            double distance = sign.blockPos.distToCenterSqr(camera);
            if (hideFar && DetailPolicy.hide(false, distance)) {
                sign.frontText = SignText.EMPTY;
                sign.backText = SignText.EMPTY;
                continue;
            }
            var style = DetailPolicy.outline(choice, sign.drawOutline, scoping, distance);
            if (style == Outline.VANILLA) continue;
            sign.drawOutline = false;
            if (style == Outline.SHADOW) ((SignShadow) sign).dust$shadow(true);
        }
    }
}
