"""Check the Fabric GameTest report and the exact archive CI will publish."""

import json
from pathlib import Path
import xml.etree.ElementTree as ET
from zipfile import ZipFile

build = Path("dust-fabric/build")
report = ET.parse(build / "run/gameTest/reports/dust-tests.xml")
tests = list(report.iter("testcase"))
if not any(case.get("name") == "ozcoden_dust_test:observer_test_observe" for case in tests):
    raise SystemExit("Missing Dust observer test")
for case in tests:
    if any(case.find(tag) is not None for tag in ("failure", "error", "skipped")):
        raise SystemExit(f"GameTest did not pass: {case.attrib}")

archive, = (build / "libs").glob("dust-*.jar")
with ZipFile(archive) as jar:
    metadata = json.loads(jar.read("fabric.mod.json"))
    if metadata["id"] != "ozcoden_dust" or metadata["environment"] != "server":
        raise SystemExit("Unexpected mod identity or environment")
    if archive.name != f"dust-{metadata['version']}.jar":
        raise SystemExit("JAR and mod versions differ")
    for name in ("fabric/DustServer", "monitor/TickWindow", "core/TickBudget"):
        jar.getinfo(f"com/ozcoden/dust/{name}.class")
    for path in jar.namelist():
        if path.endswith("/") or path == "META-INF/MANIFEST.MF":
            continue
        if path == "fabric.mod.json":
            continue
        if (not path.startswith("com/ozcoden/dust/") or not path.endswith(".class")
                or "ObserverTest" in path or "/benchmark/" in path or "/optimization/" in path):
            raise SystemExit(f"Unexpected archive entry: {path}")
print(f"Verified {len(tests)} game tests and {archive}")
