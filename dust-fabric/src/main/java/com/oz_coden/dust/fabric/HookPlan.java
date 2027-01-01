package com.oz_coden.dust.fabric;

import com.oz_coden.dust.core.FlatSettings;
import com.oz_coden.dust.server.ServerFeature;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/** Startup-only decisions. No Minecraft classes may be loaded while selecting mixins. */
record HookPlan(Set<String> disabled, Set<String> excluded) {
    private static final String MASTER = "server.mixins";
    private static final String TRIM = "server.trim";
    private static final String STAMP = "sectionStamp";
    private static final String MACHINES = "machines";
    // These render and sign hooks work together and have no independent startup switch.
    static final Set<String> CLIENT_BASE = Set.of("RenderMixin", "SignStateMixin", "SignRendererMixin");

    record Group(String key, List<String> hooks, String required, String optional, boolean client) {}

    private static Group group(String key, String... names) {
        return new Group(key, List.of(names), null, null, false);
    }

    private static Group dependent(String key, String parent, String... names) {
        return new Group(key, List.of(names), parent, null, false);
    }

    private static Group device(String key, String name) {
        return dependent(key, MACHINES, name);
    }

    private static Group client(String key, String... names) {
        return new Group(key, List.of(names), null, null, true);
    }

    static final List<Group> GROUPS = List.of(
            group("diagnostics", "RegionStorageMixin", "RegionWriteMixin", "ChunkStepMixin",
                    "SaveRequestMixin", "HolderTimingMixin", "SubmitTimingMixin", "NavigationScanMixin",
                    "AttributeReadMixin", "AttributeValueMixin", "PlayerSaveMixin", "ServerSaveMixin",
                    "ServerLevelTraceMixin", "EntityTickListTraceMixin", "ServerChunkCacheTraceMixin",
                    "ChunkMapTraceMixin", "PlayerChunkSenderTraceMixin", "MinecraftServerTraceMixin"),
            dependent("flow", STAMP, "WaterFlowMixin"),
            dependent("itemSleep", STAMP, "ItemSleepMixin", "DryItemMixin", "ItemFloorMixin"),
            group("fluids", "FluidSpreadMixin"),
            group(ServerFeature.SELECTION.id(), "ChunkSelectionMixin"),
            group(ServerFeature.LOADS.id(), "ChunkLoadMixin"),
            group(ServerFeature.BIOMES.id(), "BiomeUpscaleMixin"),
            group(ServerFeature.NOISE.id(), "NoiseMixin", "SmearAccess"),
            group(ServerFeature.PALETTES.id(), "SaveDataMixin"),
            group(ServerFeature.BLEND.id(), "BlendMixin"),
            group(ServerFeature.RANGES.id(), "RangeMixin"),
            group(ServerFeature.NAVIGATION.id(), "EmptyNavigationMixin"),
            group(ServerFeature.ORES.id(), "OreTargetsMixin"),
            group(ServerFeature.PACKING.id(), "PackingMixin"),
            group(ServerFeature.PATHS.id(), "PathMixin"),
            group(ServerFeature.UNIFORM.id(), "UniformMixin", "StrategyAccess"),
            group(ServerFeature.PACING.id(), "SavePacingMixin"),
            group(ServerFeature.WALK.id(), "WalkMixin"),
            group("repath", "RepathMixin"),
            group("memoryGate", "MemoryGateMixin"),
            group(MACHINES, "MachineDispatchMixin", "MachineBindingMixin", "MachineHandleMixin",
                    "MachineWakeMixin", "SlotWakeMixin"),
            device("crafter", "IdleCrafterMixin"),
            device("shulker", "IdleShulkerMixin"),
            device("furnace", "IdleFurnaceMixin"),
            device("brewing", "IdleBrewingMixin"),
            group("mob", "MobAiMixin"),
            group("xp", "ExperienceMixin"),
            group("drops", "DropMergeMixin", "DropBoundsMixin", "DropSectionMixin"),
            new Group(ServerFeature.ITEMS.id(), List.of("RestingItemMixin"), null, STAMP, false),
            group(ServerFeature.CANDIDATES.id(), "ItemQueryMixin", "ItemSectionMixin", "ItemDensityMixin"),
            dependent("revisit", STAMP, "RevisitMixin"),
            group(STAMP, "SectionStampMixin"),
            group("hopper", "HopperMixin", "InventoryChangeMixin", "DoubleInventoryMixin"),
            group("crop", "CropMixin"),
            group("push", "PushMixin"),
            group("decor", "DecorationMixin"),
            group("maps", "MapUpdateMixin", "MapColorMixin"),
            group("leaves", "LeafDecayMixin", "LeafScheduleMixin"),
            group("recipes", "RecipeCandidatesMixin", "ShapelessAccess"),
            group("network", "TerrainSenderMixin"),
            group(ServerFeature.GOALS.id(), "GoalLocksMixin"),
            group(ServerFeature.CONTACTS.id(), "BlockContactsMixin"),
            group(ServerFeature.COLLISIONS.id(), "CollisionBoxesMixin"),
            group(ServerFeature.SLOTS.id(), "EmptySlotMixin"),
            client("occlusion", "VisibilityMixin"),
            client("frames", "FrameModelMixin", "FrameStateAccess", "StaticModelAccess"));

    private static final Map<String, Group> BY_KEY = index();

    HookPlan {
        disabled = Set.copyOf(disabled);
        excluded = Set.copyOf(excluded);
    }

    private static Map<String, Group> index() {
        var keys = new HashMap<String, Group>();
        for (var group : GROUPS) {
            if (keys.put(group.key, group) != null) throw new IllegalStateException("Duplicate hook " + group.key);
        }
        return Map.copyOf(keys);
    }

    static HookPlan parse(List<String> lines) {
        var flags = new HashMap<String, Boolean>();
        for (String line : FlatSettings.yaml(lines)) {
            int split = line.indexOf('=');
            String key = line.substring(0, split);
            String value = line.substring(split + 1);
            if ((!key.equals(MASTER) && !key.equals(TRIM) && !BY_KEY.containsKey(key))
                    || !(value.equals("true") || value.equals("false"))
                    || flags.put(key, Boolean.valueOf(value)) != null) {
                throw new IllegalArgumentException("Invalid or repeated hook " + key);
            }
        }
        boolean trim = flags.getOrDefault(TRIM, false);
        boolean server = flags.getOrDefault(MASTER, true);
        var selected = new HashSet<String>();
        for (var group : GROUPS) {
            if (group.client || server && (!trim || flags.getOrDefault(group.key, false)
                    || MACHINES.equals(group.required) && flags.getOrDefault(MACHINES, false))) {
                include(group, flags, selected);
            }
        }
        var disabled = new HashSet<String>();
        var excluded = new HashSet<String>();
        for (var group : GROUPS) {
            if (!selected.contains(group.key)) {
                disabled.add(group.key);
                excluded.addAll(group.hooks);
            }
        }
        if (!server) excluded.add("server.*");
        return new HookPlan(disabled, excluded);
    }

    private static boolean include(Group group, Map<String, Boolean> flags, Set<String> selected) {
        if (selected.contains(group.key)) return true;
        if (!flags.getOrDefault(group.key, true)) return false;
        if (group.required != null && !include(BY_KEY.get(group.required), flags, selected)) return false;
        selected.add(group.key);
        if (group.optional != null) include(BY_KEY.get(group.optional), flags, selected);
        return true;
    }

    boolean available(String key) {
        return BY_KEY.containsKey(key) && !disabled.contains(key);
    }

    boolean allows(String name) {
        if (excluded.contains("server.*") && name.startsWith("com.oz_coden.dust.fabric.mixin.")) return false;
        return !excluded.contains(name.substring(name.lastIndexOf('.') + 1));
    }

    String describe() {
        var active = new java.util.StringJoiner(",");
        var inactive = new java.util.StringJoiner(",");
        for (var group : GROUPS) {
            if (!group.client) (available(group.key) ? active : inactive).add(group.key);
        }
        return "Dust | hooks available=" + active + " | unavailable=" + inactive;
    }
}
