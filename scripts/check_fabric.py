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
    if metadata["id"] != "oz_coden_dust" or metadata["environment"] != "server":
        raise SystemExit("Unexpected mod identity or environment")
    if metadata.get("entrypoints") != {"server": ["com.oz_coden.dust.fabric.DustServer"]}:
        raise SystemExit("Unexpected server entrypoint")
    if archive.name != f"dust-{metadata['version']}.jar":
        raise SystemExit("JAR and mod versions differ")
    config = "oz_coden_dust.mixins.json"
    if metadata.get("mixins") != [config]:
        raise SystemExit("Missing mixin configuration")
    mixins = json.loads(jar.read(config))
    hooks = {"RegionStorageMixin", "RegionWriteMixin", "ChunkStepMixin", "SaveRequestMixin", "SaveDataMixin",
             "ChunkSelectionMixin", "ChunkLoadMixin", "BiomeUpscaleMixin", "SmearAccess", "NoiseMixin", "BlendMixin",
             "HolderTimingMixin", "SubmitTimingMixin", "RangeMixin", "PathMixin", "WalkMixin",
             "NavigationScanMixin", "MobAiMixin", "AttributeReadMixin", "AttributeValueMixin",
             "PlayerSaveMixin", "ServerSaveMixin", "SavePacingMixin", "StrategyAccess", "UniformMixin", "GoalLocksMixin", "BlockContactsMixin", "CollisionBoxesMixin", "RestingItemMixin", "ItemQueryMixin", "ItemSectionMixin", "EmptySlotMixin", "HopperMixin", "CropMixin",
             "BarrelChangeMixin", "PushMixin", "DecorationMixin", "SectionStampMixin", "RevisitMixin",
             "ServerLevelTraceMixin", "EntityTickListTraceMixin", "ServerChunkCacheTraceMixin",
             "ChunkMapTraceMixin", "PlayerChunkSenderTraceMixin", "MinecraftServerTraceMixin"}
    if (mixins["package"] != "com.oz_coden.dust.fabric.mixin"
            or set(mixins["server"]) != hooks):
        raise SystemExit("Unexpected server hooks")
    for hook in hooks:
        jar.getinfo(f"com/oz_coden/dust/fabric/mixin/{hook}.class")
    for name in ("fabric/DustServer", "fabric/ServerOptions", "fabric/BarrelTransfer", "fabric/BarrelSleep", "fabric/EntityCadence", "fabric/RevisitCache", "fabric/Livestock", "fabric/ChunkObserver", "fabric/ChunkProfile", "fabric/ChunkSelection",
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
        if path in ("fabric.mod.json", config) or path in policies:
            continue
        if (not path.startswith("com/oz_coden/dust/") or not path.endswith(".class")
                or any(test in path for test in ("CollisionBoxesTest", "BlockContactsTest", "RestingItemsTest", "ItemCandidatesTest", "EmptySlotTest", "TuningTest", "BatchTest", "ObserverTest", "SelectionTest", "SelectionChecks", "ChunkLoadTest", "BiomeTest", "NoiseTest", "PaletteTest", "UniformTest", "BlendTest", "RangeTest", "SpawnTest", "SpawnBatch", "SpawnMixin", "MobPathTest", "WalkTest", "EntityTest", "GoalLocksTest", "SaveTest"))
                or any(f"/{folder}/" in path for folder in ("benchmark", "comparison", "optimization", "testmixin"))):
            raise SystemExit(f"Unexpected archive entry: {path}")
print(f"Verified {len(tests)} game tests and {archive}")
