package com.oz_coden.dust.fabric;

import com.oz_coden.dust.core.FlatSettings;
import java.io.IOException;
import java.nio.file.Files;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import net.fabricmc.loader.api.FabricLoader;
import org.objectweb.asm.tree.ClassNode;
import org.spongepowered.asm.mixin.extensibility.IMixinConfigPlugin;
import org.spongepowered.asm.mixin.extensibility.IMixinInfo;

/** Startup compatibility switches. Keep dependent hooks together, never disable accessors alone. */
public final class HookSwitches implements IMixinConfigPlugin {
    private static final Map<String, List<String>> GROUPS = Map.ofEntries(
            Map.entry("server.mixins", List.of("server.*")),
            Map.entry("server.trim", List.of()),
            Map.entry("diagnostics", List.of("RegionStorageMixin", "RegionWriteMixin", "ChunkStepMixin",
                    "SaveRequestMixin", "HolderTimingMixin", "SubmitTimingMixin", "NavigationScanMixin",
                    "AttributeReadMixin", "AttributeValueMixin", "PlayerSaveMixin", "ServerSaveMixin",
                    "ServerLevelTraceMixin", "EntityTickListTraceMixin", "ServerChunkCacheTraceMixin",
                    "ChunkMapTraceMixin", "PlayerChunkSenderTraceMixin", "MinecraftServerTraceMixin")),
            Map.entry("flow", List.of("WaterFlowMixin")),
            Map.entry("selection", List.of("ChunkSelectionMixin")),
            Map.entry("loads", List.of("ChunkLoadMixin")),
            Map.entry("biomes", List.of("BiomeUpscaleMixin")),
            Map.entry("noise", List.of("NoiseMixin", "SmearAccess")),
            Map.entry("palettes", List.of("SaveDataMixin")),
            Map.entry("blend", List.of("BlendMixin")),
            Map.entry("ranges", List.of("RangeMixin")),
            Map.entry("paths", List.of("PathMixin")),
            Map.entry("uniform", List.of("UniformMixin", "StrategyAccess")),
            Map.entry("pacing", List.of("SavePacingMixin")),
            Map.entry("walk", List.of("WalkMixin")),
            Map.entry("repath", List.of("RepathMixin")),
            Map.entry("memoryGate", List.of("MemoryGateMixin")),
            Map.entry("machines", List.of("MachineDispatchMixin", "IdleCrafterMixin", "IdleShulkerMixin", "MachineBindingMixin", "MachineHandleMixin",
                    "MachineWakeMixin", "SlotWakeMixin", "IdleFurnaceMixin", "IdleBrewingMixin")),
            Map.entry("crafter", List.of("IdleCrafterMixin")),
            Map.entry("shulker", List.of("IdleShulkerMixin")),
            Map.entry("furnace", List.of("IdleFurnaceMixin")),
            Map.entry("brewing", List.of("IdleBrewingMixin")),
            Map.entry("mob", List.of("MobAiMixin")),
            Map.entry("xp", List.of("ExperienceMixin")),
            Map.entry("drops", List.of("DropMergeMixin", "DropBoundsMixin", "DropSectionMixin")),
            Map.entry("items", List.of("RestingItemMixin")),
            Map.entry("candidates", List.of("ItemQueryMixin", "ItemSectionMixin", "ItemDensityMixin")),
            Map.entry("revisit", List.of("RevisitMixin")),
            Map.entry("sectionStamp", List.of("SectionStampMixin")),
            Map.entry("hopper", List.of("HopperMixin", "InventoryChangeMixin", "DoubleInventoryMixin")),
            Map.entry("crop", List.of("CropMixin")),
            Map.entry("push", List.of("PushMixin")),
            Map.entry("decor", List.of("DecorationMixin")),
            Map.entry("maps", List.of("MapUpdateMixin", "MapColorMixin")),
            Map.entry("leaves", List.of("LeafDecayMixin", "LeafScheduleMixin")),
            Map.entry("recipes", List.of("RecipeCandidatesMixin", "ShapelessAccess")),
            Map.entry("network", List.of("TerrainSenderMixin")),
            Map.entry("goals", List.of("GoalLocksMixin")),
            Map.entry("contacts", List.of("BlockContactsMixin")),
            Map.entry("collisions", List.of("CollisionBoxesMixin")),
            Map.entry("slots", List.of("EmptySlotMixin")),
            Map.entry("occlusion", List.of("VisibilityMixin")),
            Map.entry("frames", List.of("FrameModelMixin", "FrameStateAccess", "StaticModelAccess")));

    // The plugin runs before command registration. Keep the startup decision immutable
    // across runtime policy reloads and use the same groups for trim and availability.
    private static Set<String> blocked = Set.of();

    static boolean available(String feature) {
        return available(blocked, feature);
    }

    static boolean available(Set<String> disabled, String feature) {
        var hooks = GROUPS.get(feature);
        return hooks != null && !disabled.contains("server.*") && hooks.stream().noneMatch(disabled::contains);
    }

    static Set<String> parse(List<String> lines) {
        var seen = new HashSet<String>();
        var result = new HashSet<String>();
        var requested = new HashSet<String>();
        for (String line : FlatSettings.yaml(lines)) {
            String[] pair = line.split("=");
            String key = pair[0];
            if (!GROUPS.containsKey(key) || !seen.add(key) || !Set.of("true", "false").contains(pair[1])) {
                throw new IllegalArgumentException("Invalid or repeated hook " + key);
            }
            if (pair[1].equals("false")) result.addAll(GROUPS.get(key));
            else requested.add(key);
        }
        if (requested.contains("server.trim")) {
            // Do not load a Minecraft class or rely on a game config being available in the plugin.
            Set<String> include = new HashSet<>();
            var devices = List.of("furnace", "brewing", "crafter", "shulker");
            if (devices.stream().anyMatch(requested::contains) && !requested.contains("machines")) {
                include.addAll(GROUPS.get("machines"));
                for (String key : devices) if (!requested.contains(key)) include.removeAll(GROUPS.get(key));
            }
            if (requested.contains("flow") || requested.contains("items") || requested.contains("revisit")) {
                include.addAll(GROUPS.get("sectionStamp"));
            }
            for (String key : requested) include.addAll(GROUPS.get(key));
            GROUPS.forEach((key, names) -> {
                if (!key.startsWith("server.") && !key.equals("occlusion") && !key.equals("frames")) {
                    for (String name : names) if (!include.contains(name)) result.add(name);
                }
            });
        }
        return Set.copyOf(result);
    }

    @Override public void onLoad(String pkg) {
        var file = FabricLoader.getInstance().getConfigDir().resolve("dust-hooks.yml");
        blocked = Set.of();
        if (Files.notExists(file)) return;
        try {
            blocked = parse(Files.readAllLines(file));
            if (!blocked.isEmpty()) System.getLogger("Dust").log(System.Logger.Level.INFO, "Disabled hooks " + blocked);
        } catch (IOException | IllegalArgumentException error) {
            throw new IllegalStateException("Check " + file + ": " + error.getMessage(), error);
        }
    }

    @Override public boolean shouldApplyMixin(String target, String name) {
        return allowed(blocked, name);
    }

    static boolean allowed(Set<String> blocked, String name) {
        if (blocked.contains("server.*") && name.startsWith("com.oz_coden.dust.fabric.mixin.")) return false;
        return !blocked.contains(name.substring(name.lastIndexOf('.') + 1));
    }

    @Override public String getRefMapperConfig() { return null; }
    @Override public List<String> getMixins() { return null; }
    @Override public void acceptTargets(Set<String> targets, Set<String> others) {}
    @Override public void preApply(String target, ClassNode node, String name, IMixinInfo info) {}
    @Override public void postApply(String target, ClassNode node, String name, IMixinInfo info) {}
}
