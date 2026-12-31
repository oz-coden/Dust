"""Check the Fabric GameTest report and the exact archive CI will publish."""

import json
from pathlib import Path
import xml.etree.ElementTree as ET
from zipfile import ZipFile

build = Path("dust-fabric/build")
report = ET.parse(build / "run/gameTest/reports/dust-tests.xml")
tests = list(report.iter("testcase"))
if not any(case.get("name") == "oz_coden_dust_test:observer_test_observe" for case in tests):
    raise SystemExit("Missing Dust observer test")
for case in tests:
    if any(case.find(tag) is not None for tag in ("failure", "error", "skipped")):
        raise SystemExit(f"GameTest did not pass: {case.attrib}")

archive, = (build / "libs").glob("dust-*.jar")
with ZipFile(archive) as jar:
    metadata = json.loads(jar.read("fabric.mod.json"))
    if metadata["id"] != "oz_coden_dust" or metadata["environment"] != "*":
        raise SystemExit("Unexpected mod identity or environment")
    if metadata.get("entrypoints") != {
            "server": ["com.oz_coden.dust.fabric.DustServer"],
            "client": ["com.oz_coden.dust.fabric.client.DustClient"]}:
        raise SystemExit("Unexpected entrypoints")
    if archive.name != f"dust-{metadata['version']}.jar":
        raise SystemExit("JAR and mod versions differ")
    config = "oz_coden_dust.mixins.json"
    client = "oz_coden_dust.client.mixins.json"
    if metadata.get("mixins") != [config, {"config": client, "environment": "client"}]:
        raise SystemExit("Missing mixin configuration")
    client_hooks = json.loads(jar.read(client))
    expected_client = ["RenderMixin", "SignStateMixin", "SignRendererMixin", "FrameModelMixin", "FrameStateAccess", "StaticModelAccess", "VisibilityMixin"]
    for hook in expected_client:
        jar.getinfo(f"com/oz_coden/dust/fabric/client/mixin/{hook}.class")
    if (client_hooks["package"] != "com.oz_coden.dust.fabric.client.mixin"
            or client_hooks["client"] != expected_client or client_hooks.get("mixins") or client_hooks.get("server")):
        raise SystemExit("Unexpected client hooks")
    mixins = json.loads(jar.read(config))
    for config_data in (mixins, client_hooks):
        if config_data.get("plugin") != "com.oz_coden.dust.fabric.HookSwitches":
            raise SystemExit("Missing startup switches")
    for name in ("fabric/HookSwitches", "fabric/MachineSleep", "fabric/WaterFlow", "client/ClientPolicy", "core/FlatSettings"):
        jar.getinfo(f"com/oz_coden/dust/{name}.class")
    if mixins.get("mixins") or mixins.get("client"):
        raise SystemExit("Server hooks must be dedicated-only")
    for name in ("server/ServerPolicy", "server/ServerCadence", "client/DetailPolicy", "core/Percentiles",
                 "minecraft/CraftingCandidates", "minecraft/ChunkPacketCodec", "fabric/FabricRecipes",
                 "network/ChunkHistory", "fabric/TerrainChannel", "fabric/client/TerrainReceiver", "network/ReuseWindow", "client/BatchPlan", "client/FrameSamples", "client/WallProjection",
                 "fabric/client/ScreenWall", "fabric/client/WorldOcclusion", "client/Occlusion",
                 "client/GearPolicy", "fabric/client/GearDisplay",
                 "fabric/PeerChannel", "fabric/client/DustClient", "fabric/client/mixin/RenderMixin"):
        jar.getinfo(f"com/oz_coden/dust/{name}.class")
    hooks = {"RegionStorageMixin", "RegionWriteMixin", "ChunkStepMixin", "SaveRequestMixin", "SaveDataMixin",
             "ChunkSelectionMixin", "ChunkLoadMixin", "BiomeUpscaleMixin", "SmearAccess", "NoiseMixin", "BlendMixin",
             "HolderTimingMixin", "SubmitTimingMixin", "RangeMixin", "PathMixin", "WalkMixin",
             "NavigationScanMixin", "MobAiMixin", "AttributeReadMixin", "AttributeValueMixin",
             "PlayerSaveMixin", "ServerSaveMixin", "SavePacingMixin", "StrategyAccess", "UniformMixin", "GoalLocksMixin", "BlockContactsMixin", "CollisionBoxesMixin", "RestingItemMixin", "ItemQueryMixin", "ItemSectionMixin", "ItemDensityMixin", "MemoryGateMixin", "RepathMixin", "IdleFurnaceMixin", "IdleBrewingMixin", "WaterFlowMixin", "IdleCrafterMixin", "IdleShulkerMixin", "MachineBindingMixin", "MachineHandleMixin", "MachineDispatchMixin", "MachineWakeMixin", "SlotWakeMixin", "EmptySlotMixin", "HopperMixin", "CropMixin",
             "InventoryChangeMixin", "DoubleInventoryMixin", "PushMixin", "DecorationMixin", "MapUpdateMixin", "MapColorMixin", "LeafDecayMixin", "LeafScheduleMixin", "RecipeCandidatesMixin", "ShapelessAccess", "TerrainSenderMixin", "SectionStampMixin", "RevisitMixin", "ExperienceMixin", "DropMergeMixin", "DropBoundsMixin", "DropSectionMixin",
             "ServerLevelTraceMixin", "EntityTickListTraceMixin", "ServerChunkCacheTraceMixin",
             "ChunkMapTraceMixin", "PlayerChunkSenderTraceMixin", "MinecraftServerTraceMixin"}
    switches = jar.read("com/oz_coden/dust/fabric/HookSwitches.class")
    if any(name.encode() not in switches for name in hooks):
        raise SystemExit("Unclassified server hook in trim mode")
    if (mixins["package"] != "com.oz_coden.dust.fabric.mixin"
            or set(mixins["server"]) != hooks):
        raise SystemExit("Unexpected server hooks")
    for hook in hooks:
        jar.getinfo(f"com/oz_coden/dust/fabric/mixin/{hook}.class")
    for name in ("fabric/DustServer", "fabric/ServerOptions", "fabric/DropIndex", "fabric/DropPile", "fabric/HopperRoute", "fabric/BarrelTransfer", "fabric/BarrelSleep", "fabric/EntityCadence", "fabric/RevisitCache", "fabric/Livestock", "fabric/ChunkObserver", "fabric/ChunkProfile", "fabric/ChunkSelection",
                 "fabric/ChunkLoads", "fabric/BiomeUpscale", "fabric/TerrainNoise", "fabric/NoiseColumns", "fabric/SavePalettes",
                 "fabric/SavePacing", "fabric/UniformPacking", "fabric/GoalLocks", "fabric/BlockContacts", "fabric/CollisionBoxes", "fabric/RestingItems", "fabric/ItemCandidates", "fabric/SlotSnapshot", "fabric/EntityProfile", "fabric/FeatureTrial", "fabric/MobPaths", "fabric/WalkColumns", "fabric/ChunkRanges",
                 "fabric/BlendTiles", "fabric/StructureBlend", "fabric/TickProbe", "monitor/TickPhases", "monitor/TickTrace", "fabric/TraceProfile", "monitor/TickWindow", "monitor/ChunkTimings", "monitor/ChunkActivity", "monitor/ServerMonitor", "core/EagerSavePolicy", "core/EagerSaveBudget", "core/TickBudget"):
        jar.getinfo(f"com/oz_coden/dust/{name}.class")
    policies = {f"com/oz_coden/dust/optimization/{name}.class"
                for name in ("CandidateFilter", "EmptyChunkDispatch", "BiomeCell", "RangeResults")}
    for policy in policies:
        jar.getinfo(policy)
    for path in jar.namelist():
        if path.endswith("/") or path == "META-INF/MANIFEST.MF":
            continue
        if path.endswith(".class"):
            code = jar.read(path)
            if "/fabric/client/" not in path and any(token in code for token in (
                    b"net/minecraft/client/", b"net/fabricmc/fabric/api/client/",
                    b"com/oz_coden/dust/fabric/client/", b"com/oz_coden/dust/client/")) and "/dust/client/" not in path:
                raise SystemExit(f"Client dependency in shared or server class: {path}")
            if "/dust/fabric/" not in path:
                if any(token in code for token in (b"net/fabricmc/", b"com/oz_coden/dust/fabric/",
                                                   b"net/neoforged/", b"net/minecraftforge/")):
                    raise SystemExit(f"Loader dependency outside adapter: {path}")
                if "/dust/minecraft/" not in path:
                    if b"net/minecraft/" in code or b"com/oz_coden/dust/minecraft/" in code:
                        raise SystemExit(f"Game dependency in policy: {path}")
                    if int.from_bytes(code[6:8], "big") != 61:
                        raise SystemExit(f"Expected Java 17 shared class: {path}")
        if path in ("fabric.mod.json", config, client) or path in policies:
            continue
        if (not path.startswith("com/oz_coden/dust/") or not path.endswith(".class")
                or any(test in path for test in ("DispatchTest", "DensityTest", "TransportTest", "InventoryTest", "MemoryTest", "ExperienceTest", "CollisionBoxesTest", "BlockContactsTest", "RestingItemsTest", "ItemCandidatesTest", "EmptySlotTest", "TuningTest", "BatchTest", "ObserverTest", "SelectionTest", "SelectionChecks", "ChunkLoadTest", "BiomeTest", "NoiseTest", "PaletteTest", "UniformTest", "BlendTest", "RangeTest", "SpawnTest", "SpawnBatch", "SpawnMixin", "MobPathTest", "WalkTest", "EntityTest", "GoalLocksTest", "SaveTest"))
                or any(f"/{folder}/" in path for folder in ("benchmark", "comparison", "optimization", "testmixin"))):
            raise SystemExit(f"Unexpected archive entry: {path}")
print(f"Verified {len(tests)} game tests and {archive}")
