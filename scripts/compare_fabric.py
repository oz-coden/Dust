"""Run the same server workload in fresh Fabric GameTest processes and check every result."""

import argparse
import hashlib
import json
import os
from pathlib import Path
import re
import shutil
import statistics
import subprocess
import tempfile
import time
import xml.etree.ElementTree as ET

BUILD = Path(__file__).resolve().parents[1] / "dust-fabric/build/comparison"
DIMENSION = Path("world/dimensions/oz_coden_dust_test/terrain_a")
SWITCHES = ("noise", "biomes", "loads", "selection", "palettes", "uniform", "blend", "ranges")
CONTROLS = (*SWITCHES, "paths", "walk", "goals", "contacts", "collisions", "items", "candidates", "slots")
# This workload has no players or mob navigation. Exercise the mob switches in the server GameTest.
MODES = ("fabric", "off", *SWITCHES, "all")
CENTERS = ((-120, 450), (-63, 349), (-6, 248), (51, 147), (108, 46))
ROUTE = tuple(f"{x},{z}" for x, z in CENTERS[1:])
EXPECTED = {(x + i, z + j) for x, z in CENTERS for i in range(-11, 12) for j in range(-11, 12)}
TEST = "oz_coden_dust_compare:workload_compare"
ENVIRONMENT = ("java", "arch", "processors", "maxHeap", "minecraft", "fabricloader", "fabric-api")
INVARIANTS = ("structures", "terrain", "originals", *ENVIRONMENT)


def require(condition, message):
    if not condition:
        raise ValueError(message)


def order(round_index):
    # Reverse each pair. Rotate the starting case for subsequent pairs.
    start = (round_index // 2) % len(MODES)
    modes = MODES[start:] + MODES[:start]
    return modes[::-1] if round_index % 2 else modes


def check_xml(path):
    tests = list(ET.parse(path).iter("testcase"))
    require(sum(t.get("name") == TEST for t in tests) == 1, "Workload GameTest did not run exactly once")
    for case in tests:
        require(not any(case.find(tag) is not None for tag in ("failure", "error", "skipped")),
                f"Unsuccessful test {case.attrib}")


def check_regions(folder):
    """Check the location table in each closed region. Count the warm-up neighborhood too."""
    seen = set()
    payload = 0
    for path in folder.glob("r.*.*.mca"):
        _, rx, rz, _ = path.name.split(".")
        size = path.stat().st_size
        with path.open("rb") as stream:
            table = stream.read(4096)
            require(len(table) == 4096, f"Truncated region {path.name}")
            used = {0, 1}
            for i in range(1024):
                entry = int.from_bytes(table[4*i:4*i+4], "big")
                if not entry:
                    continue
                start, sectors = divmod(entry, 256)
                span = range(start, start + sectors)
                require(sectors and used.isdisjoint(span) and (start + sectors) * 4096 <= size,
                        f"Invalid location {path.name} at {i}")
                used.update(span)
                stream.seek(start * 4096)
                length = int.from_bytes(stream.read(4), "big")
                require(1 < length <= sectors * 4096 - 4, f"Invalid length {path.name} at {i}")
                payload += length
                pos = (int(rx) * 32 + i % 32, int(rz) * 32 + i // 32)
                require(pos not in seen, f"Duplicate region record {pos}")
                seen.add(pos)
    require(seen == EXPECTED, f"Missing {len(EXPECTED - seen)} or extra {len(seen - EXPECTED)} terrain records")
    return {"records": len(seen), "recordBytes": payload}


def gc_pauses(lines, start, end):
    """Count pauses whose completion was logged in the measured JVM uptime interval."""
    require(0 <= start <= end, "Invalid measurement window")
    result = []
    for line in lines:
        if " Pause " not in line:
            continue
        match = re.fullmatch(r"\[(\d+)ms\] GC\(\d+\) Pause .* (\d+(?:\.\d+)?)ms", line)
        require(match, f"Unexpected GC log format: {line}")
        if start <= int(match[1]) <= end:
            result.append(float(match[2]))
    return result


def validate(mode, data):
    require(data["mode"] == mode and data["dust"] is (mode != "fabric"), f"Wrong setup for {mode}")
    require(0 < data["serverAllocatedBytes"] <= data["allocatedBytes"], "Invalid allocation totals")
    require(isinstance(data["gcPausesMs"], list) and all(isinstance(v, (float, int)) and 0 <= v < float("inf")
            for v in data["gcPausesMs"]), "Invalid GC pause")
    require(data["drainInterval"] == (2 if mode == "profile" else len(ROUTE)), "Wrong drain schedule")
    require(data["records"] == len(EXPECTED) and data["recordBytes"] > 0, "Incomplete region files")
    require(tuple(data["terrain"]) == ROUTE and data["readbacks"] == len(ROUTE), "Incomplete route")
    require(all(re.fullmatch("[0-9a-f]{64}", h) for h in data["terrain"].values()), "Invalid terrain digest")
    require(len(data["originals"]) == len(ROUTE), "Missing original marker states")
    durations = data["generationNs"]
    require(len(durations) == len(ROUTE) and all(n > 0 for n in durations), "Missing generation times")
    require(data["throughFlushNs"] >= sum(durations) + data["drainNs"] and data["drainNs"] > 0, "Invalid flush")
    require(data["batches"] == 256 and data["sendNs"] > 0, "Incomplete sender workload")
    require(set(data["counters"]) == (set() if mode == "fabric" else set(CONTROLS)), "Missing controls")
    if mode != "fabric":
        require(re.search(r"generated=4 existing=0 unloaded=4 \| region reads=4 empty=2116 writes=2116 recordBytes=[1-9]",
                          data["chunks"]), data["chunks"])
    counts = {}
    for name, report in data["counters"].items():
        active = mode in (name, "all")
        checking = mode == "verify" and name in ("palettes", "uniform", "blend", "paths", "walk", "goals", "contacts", "collisions", "items", "candidates", "slots")
        state = "verify" if checking else "on" if active else "off"
        prefix = f"Dust | {name} {state} | "
        require(report.startswith(prefix), report)
        rest = report[len(prefix):]
        if name == "candidates":
            require(rest == "sections=0 entries=0 fallback=0 mismatches=0", report)
            continue
        if name == "items":
            require(rest == "checks=0 clear=0 fallback=0 mismatches=0", report)
            continue
        if name == "collisions":
            require(rest == "checks=0 shifts=0 fallback=0 mismatches=0", report)
            continue
        if name == "slots":
            require(rest == "checked=0 empty=0 fallback=0 mismatches=0", report)
            continue
        if name == "contacts":
            require(rest == "scans=0 still=0 fallback=0 mismatches=0", report)
            continue
        if name == "goals":
            require(rest == "passes=0 locks=0 fallback=0 mismatches=0", report)
            continue
        if name == "walk":
            require(rest == "columns=0 cells=0 fallback=0 mismatches=0", report)
            continue
        if name == "paths":
            require(rest == "paths=0 nodes=0 fallback=0 mismatches=0", report)
            continue
        if name == "ranges":
            match = re.fullmatch(r"grid3=(\d+) grid5=(\d+) fallback=0", rest)
            require(match is not None, report)
            small, large = map(int, match.groups())
            if active:
                require(small > 0, report)
                counts[name] = [small, large]
            else:
                require(small == large == 0, report)
            continue
        if name == "blend":
            match = re.fullmatch(r"volumes=(\d+) skipped=(\d+) mismatches=0", rest)
            require(match is not None, report)
            volumes, skipped = map(int, match.groups())
            if data["structures"] and (active or checking):
                require(0 < volumes <= 100 and 0 < skipped <= volumes * 16 * 384 * 16 * 256, report)
            else:
                require(volumes == skipped == 0, report)
            if active:
                counts[name] = [volumes, skipped]
            continue
        if name == "uniform":
            match = re.fullmatch(r"checked=(\d+) skipped=(\d+) mismatches=0", rest)
            require(match, report)
            checked, skipped = map(int, match.groups())
            # Each initial neighbor has at least one eligible block and biome section.
            minimum = 1920 * 2 if mode == "all" else 1920 * 24 * 2
            require(checked >= minimum if checking else checked == 0, report)
            require(skipped >= minimum if active else skipped == 0, report)
            if active:
                counts[name] = [skipped]
            continue
        if name == "palettes":
            match = re.fullmatch(r"checked=(\d+) reused=(\d+) mismatches=0", rest)
            require(match is not None, report)
            checked, reused = map(int, match.groups())
            # Each of 1,920 early neighbors has 24 uniform sections and two eligible palettes.
            # Seed the first pair independently for every save.
            expected = 1920 * 23 * 2
            require(checked == (expected if checking else 0) and reused == (expected if active else 0), report)
            if active:
                counts[name] = [reused]
            continue
        if name == "loads":
            stages = re.fullmatch(r"upgrade empty=(\d+) inline=(\d+) forwarded=0 \| parse empty=(\d+) inline=(\d+) forwarded=0", rest)
            require(stages and len(set(stages.groups())) == 1, report)
            values = [int(stages[1])]
        else:
            pattern = {"noise": r"plain=(\d+) smeared=(\d+) mismatches=0",
                       "biomes": r"cells=(\d+) blocks=(\d+) mismatches=0",
                       "selection": r"checked=0 mismatches=0 applied=(\d+)"}[name]
            match = re.fullmatch(pattern, rest)
            require(match, report)
            values = [int(v) for v in match.groups()]
        require(all(v > 0 if active else v == 0 for v in values), report)
        if active:
            if name == "selection":
                require(values == [320], report)
            if name == "loads":
                require(values == [2116], report)
            counts[name] = values
    if mode == "profile":
        sample = data["execution"]
        require(0 <= sum(sample["top"].values()) <= sample["worldgen"] <= sample["samples"],
                "Inconsistent execution sample counts")
        allocation = sample["allocations"]
        weights = allocation["top"]
        require(all(isinstance(allocation[k], int) and allocation[k] >= 0 for k in ("samples", "excluded", "weight"))
                and len(weights) <= min(20, allocation["samples"])
                and all(isinstance(n, int) and n >= 0 for n in weights.values())
                and sum(weights.values()) <= allocation["weight"], "Inconsistent allocation sample weights")
        stages = data["stages"]
        require("pending=0 failed=0 skipped=0" in stages, stages)
        for stage, count in (("initial_load", 2116), ("terrain", 100), ("full", 4),
                             ("save_request", 2116), ("region_write", 2116)):
            require(f"\n{stage} n={count} " in stages, stages)
    return counts


def check_round(rows):
    require(sorted(row["mode"] for row in rows) == sorted(MODES), "Missing or duplicated comparison case")
    reference = next(row for row in rows if row["mode"] == "fabric")
    counts = {}
    for row in rows:
        mode = row["mode"]
        counts[mode] = validate(mode, row)
        for field in INVARIANTS:
            require(row[field] == reference[field], f"{mode} differs from Fabric in {field}")
    for name in SWITCHES:
        if name == "uniform":
            # Reusing an encoded tag bypasses exactly one pack in this workload.
            require(counts[name][name][0] == counts["all"][name][0] + counts["all"]["palettes"][0],
                    "Inconsistent uniform and palette overlap")
            continue
        require(counts[name][name] == counts["all"][name], f"Work count changed for {name}")


def launch(runtime, root, mode, timeout, *, structures=False, audit=False, reopen=False):
    """Start a new JVM. On reopen only the closed dimension is carried across."""
    mods = root / "mods"
    shutil.copytree(runtime / "mods", mods)
    shutil.copy2(runtime / "comparison.jar", mods)
    if mode != "fabric":
        shutil.copy2(runtime / "dust.jar", mods)
        # The comparison workload turns on only the switches under test.
        (root / "config").mkdir()
        (root / "config/dust.yml").write_text("preset: vanilla\n", encoding="utf-8")
    command = ["java", "-XX:ActiveProcessorCount=3", "-Xms512m", "-Xmx1536m",
               "-Xlog:gc:file=gc.log:uptimemillis",
               "-Dfabric-api.gametest", f"-Dfabric-api.gametest.report-file={root / 'results.xml'}",
               f"-Ddust.compare={mode}", f"-Ddust.compare.structures={str(structures).lower()}",
               f"-Ddust.compare.audit={str(audit).lower()}", f"-Ddust.compare.reopen={str(reopen).lower()}",
               "-cp", (runtime / "classpath.txt").read_text().strip(),
               "net.fabricmc.loader.impl.launch.knot.KnotServer", "nogui"]
    log = root / "server.log"
    start = time.monotonic()
    try:
        with log.open("w") as stream:
            proc = subprocess.run(command, cwd=root, stdout=stream, stderr=subprocess.STDOUT, timeout=timeout)
        require(proc.returncode == 0, f"{mode}: GameTestServer exited with status {proc.returncode}")
        check_xml(root / "results.xml")
        row = json.loads((root / ("reopened.json" if reopen else "workload.json")).read_text())
        require(row["structures"] is structures, "Wrong structure setting")
        if not reopen:
            row["gcPausesMs"] = gc_pauses((root / "gc.log").read_text().splitlines(),
                                            row["startUptimeMs"], row["endUptimeMs"])
            row.update(check_regions(root / DIMENSION / "region"))
            validate(mode, row)
    except Exception:
        print(log.read_text(errors="replace")[-18000:])
        raise
    end = "reopened" if reopen else f"through flush {row['throughFlushNs']/1e6:.1f} ms"
    print(f"{mode:10} process {time.monotonic() - start:.1f}s, {end}", flush=True)
    return row


def run(runtime, mode, timeout, *, structures=False):
    with tempfile.TemporaryDirectory(prefix="dust-compare-") as directory:
        return launch(runtime, Path(directory), mode, timeout, structures=structures)


def summary(rounds):
    lines = ["## Fabric workload", "",
             f"Structure generation: {rounds[0][0]['structures']}.",
             "Every process completed four center readbacks, 2,645 region records including warm-up, and 256 measured batches.",
             f"Median values across {len(rounds)} run(s) per mode. Times are in milliseconds. Each process generates four fresh centers.",
             "Through flush includes all four requests, marker edits, unloads and the final save. Send covers 256 queue calls separately.",
             "", "| Mode | Generation | Drain + flush | Through flush | CPU | GC | Send | Allocated MiB | Longest GC pause |",
             "| --- | ---: | ---: | ---: | ---: | ---: | ---: | ---: | ---: |"]
    for mode in MODES:
        rows = [row for group in rounds for row in group if row["mode"] == mode]
        metrics = [statistics.median(sum(r["generationNs"]) for r in rows) / 1e6]
        for field in ("drainNs", "throughFlushNs", "cpuNs", "gcMillis", "sendNs"):
            metrics.append(statistics.median(r[field] for r in rows) / (1 if field == "gcMillis" else 1e6))
        metrics.append(statistics.median(r["allocatedBytes"] for r in rows) / 1048576)
        metrics.append(statistics.median(max(r["gcPausesMs"], default=0) for r in rows))
        lines.append("| " + mode + " | " + " | ".join(f"{v:.2f}" for v in metrics) + " |")
    lines.extend(["", "Correctness checks passed. No timing threshold. This test has no connected players.",
                  "The selection-only case exercises its switch after the terrain interval.",
                  "", "### Individual runs through flush (ms)", "",
                  "| Round | " + " | ".join(MODES) + " |", "| --- |" + " ---: |" * len(MODES)])
    for i, rows in enumerate(rounds, 1):
        times = {r["mode"]: r["throughFlushNs"] / 1e6 for r in rows}
        lines.append(f"| {i} | " + " | ".join(f"{times[m]:.2f}" for m in MODES) + " |")
    lines.append("")
    if len(rounds) < 2:
        lines.append("This single pass checks coverage only. Repeat with reversed order to compare performance.")
    return "\n".join(lines) + "\n"


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--rounds", type=int, default=2, help="reverse order on alternate rounds")
    parser.add_argument("--timeout", type=int, default=300, help="seconds per JVM including shutdown")
    parser.add_argument("--structures", action="store_true", help="generate natural structures on the same route")
    parser.add_argument("--profile", action="store_true", help="run a separate stage timing pass")
    parser.add_argument("--output", type=Path, help="new directory for results")
    args = parser.parse_args()
    if args.rounds < 1 or args.timeout < 1:
        parser.error("rounds and timeout must be positive")
    runtime = BUILD / "runtime"
    if not (runtime / "classpath.txt").is_file():
        parser.error("run gradle -Pfabric :dust-fabric:prepareComparison first")
    if args.output:
        output = args.output
        output.mkdir(parents=True)
    else:
        output = Path(tempfile.mkdtemp(prefix="results-", dir=BUILD))
    print(f"Report directory: {output}", flush=True)
    rounds = []
    for index in range(args.rounds):
        rows = []
        for mode in order(index):
            print(f"Round {index + 1} starting {mode}", flush=True)
            row = run(runtime, mode, args.timeout, structures=args.structures)
            (output / f"{index + 1:02}-{mode}.json").write_text(json.dumps(row, indent=2) + "\n")
            rows.append(row)
        check_round(rows)
        if rounds:
            require(all(rows[0][k] == rounds[0][0][k] for k in INVARIANTS),
                    "Terrain differs across rounds")
        rounds.append(rows)
    if args.profile:
        profile = run(runtime, "profile", args.timeout, structures=args.structures)
        require(all(profile[k] == rounds[0][0][k] for k in INVARIANTS), "Profile changed terrain")
        (output / "profile.json").write_text(json.dumps(profile, indent=2) + "\n")
        print(profile["stages"])
        print("Generation sample counts", json.dumps(profile["execution"]))
    report = summary(rounds)
    report += f"\nDust JAR SHA-256: `{hashlib.sha256((runtime / 'dust.jar').read_bytes()).hexdigest()}`\n"
    (output / "summary.md").write_text(report)
    print(report)
    if "GITHUB_STEP_SUMMARY" in os.environ:
        with open(os.environ["GITHUB_STEP_SUMMARY"], "a") as stream:
            stream.write(report)


if __name__ == "__main__":
    main()
