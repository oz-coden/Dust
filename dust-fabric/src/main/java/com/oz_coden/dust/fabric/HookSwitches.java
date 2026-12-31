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
            Map.entry("selection", List.of("ChunkSelectionMixin")),
            Map.entry("loads", List.of("ChunkLoadMixin")),
            Map.entry("biomes", List.of("BiomeUpscaleMixin")),
            Map.entry("noise", List.of("NoiseMixin")),
            Map.entry("palettes", List.of("SaveDataMixin")),
            Map.entry("blend", List.of("BlendMixin")),
            Map.entry("ranges", List.of("RangeMixin")),
            Map.entry("paths", List.of("PathMixin")),
            Map.entry("uniform", List.of("UniformMixin")),
            Map.entry("pacing", List.of("SavePacingMixin")),
            Map.entry("walk", List.of("WalkMixin")),
            Map.entry("repath", List.of("RepathMixin")),
            Map.entry("memoryGate", List.of("MemoryGateMixin")),
            Map.entry("furnace", List.of("IdleFurnaceMixin")),
            Map.entry("brewing", List.of("IdleBrewingMixin")),
            Map.entry("mob", List.of("MobAiMixin")),
            Map.entry("xp", List.of("ExperienceMixin")),
            Map.entry("drops", List.of("DropMergeMixin", "DropBoundsMixin", "DropSectionMixin")),
            Map.entry("items", List.of("RestingItemMixin")),
            Map.entry("candidates", List.of("ItemQueryMixin", "ItemSectionMixin", "ItemDensityMixin")),
            Map.entry("revisit", List.of("RevisitMixin", "SectionStampMixin")),
            Map.entry("hopper", List.of("HopperMixin", "InventoryChangeMixin", "DoubleInventoryMixin")),
            Map.entry("crop", List.of("CropMixin")),
            Map.entry("push", List.of("PushMixin")),
            Map.entry("decor", List.of("DecorationMixin")),
            Map.entry("maps", List.of("MapUpdateMixin")),
            Map.entry("leaves", List.of("LeafDecayMixin")),
            Map.entry("recipes", List.of("RecipeCandidatesMixin", "ShapelessAccess")),
            Map.entry("network", List.of("TerrainSenderMixin")),
            Map.entry("goals", List.of("GoalLocksMixin")),
            Map.entry("contacts", List.of("BlockContactsMixin")),
            Map.entry("collisions", List.of("CollisionBoxesMixin")),
            Map.entry("slots", List.of("EmptySlotMixin")),
            Map.entry("occlusion", List.of("VisibilityMixin")),
            Map.entry("frames", List.of("FrameModelMixin", "FrameStateAccess", "StaticModelAccess")));

    private Set<String> blocked = Set.of();

    static Set<String> parse(List<String> lines) {
        var seen = new HashSet<String>();
        var result = new HashSet<String>();
        for (String line : FlatSettings.yaml(lines)) {
            String[] pair = line.split("=");
            String key = pair[0];
            if (!GROUPS.containsKey(key) || !seen.add(key) || !Set.of("true", "false").contains(pair[1])) {
                throw new IllegalArgumentException("Invalid or repeated hook " + key);
            }
            if (pair[1].equals("false")) result.addAll(GROUPS.get(key));
        }
        return Set.copyOf(result);
    }

    @Override public void onLoad(String pkg) {
        var file = FabricLoader.getInstance().getConfigDir().resolve("dust-hooks.yml");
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
