"""Verify the standalone Paper and Forge observer artifacts without a running world."""

from pathlib import Path
import sys
import tomllib
from zipfile import ZipFile

platform, = sys.argv[1:]
if platform not in ("paper", "forge"):
    raise SystemExit("Expected paper or forge")
archive, = Path(f"dust-{platform}/build/libs").glob("dust-*.jar")
version = archive.stem.removeprefix(f"dust-{platform}-")
entry = f"com.oz_coden.dust.{platform}.Dust{platform.title()}"
expected = {entry.replace(".", "/") + ".class"}
for name in ("core/TickBudget", "core/Percentiles", "monitor/ServerMonitor", "monitor/TickWindow",
             "monitor/TickWindow$Stats", "monitor/ChunkActivity", "monitor/ChunkActivity$Stats"):
    expected.add(f"com/oz_coden/dust/{name}.class")

with ZipFile(archive) as jar:
    files = [name for name in jar.namelist() if not name.endswith("/")]
    if len(set(files)) != len(files) or jar.testzip() is not None:
        raise SystemExit("Corrupt archive or duplicate entry")
    if platform == "paper":
        expected.add("plugin.yml")
        lines = jar.read("plugin.yml").decode().splitlines()
        for line in (f"main: {entry}", f"version: '{version}'", "    permission: dust.admin", "    default: op"):
            if line not in lines:
                raise SystemExit(f"Missing plugin setting {line}")
    else:
        expected.add("META-INF/mods.toml")
        mod, = tomllib.loads(jar.read("META-INF/mods.toml").decode())["mods"]
        if mod["modId"] != "oz_coden_dust" or mod["version"] != version:
            raise SystemExit("Wrong Forge metadata")
    expected.add("META-INF/MANIFEST.MF")
    if set(files) != expected:
        raise SystemExit(f"Unexpected archive contents {set(files) ^ expected}")
print(f"Verified {archive}")
