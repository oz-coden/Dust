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
SWITCHES = ("noise", "biomes", "loads", "selection")
MODES = ("fabric", "off", *SWITCHES, "all")
ROUTE = ("-63,349", "-6,248", "51,147", "108,46")
TEST = "ozcoden_dust_compare:workload_compare"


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


def validate(mode, data):
    require(data["mode"] == mode and data["dust"] is (mode != "fabric"), f"Wrong setup for {mode}")
    require(tuple(data["terrain"]) == ROUTE and data["readbacks"] == len(ROUTE), "Incomplete route")
    require(all(re.fullmatch("[0-9a-f]{64}", h) for h in data["terrain"].values()), "Invalid terrain digest")
    require(len(data["originals"]) == len(ROUTE), "Missing original marker states")
    durations = data["generationNs"]
    require(len(durations) == len(ROUTE) and all(n > 0 for n in durations), "Missing generation times")
    require(data["throughFlushNs"] >= sum(durations) + data["flushNs"] and data["flushNs"] > 0, "Invalid flush")
    require(data["batches"] == 256 and data["sendNs"] > 0, "Incomplete sender workload")
    require(set(data["counters"]) == (set() if mode == "fabric" else set(SWITCHES)), "Missing controls")
    counts = {}
    for name, report in data["counters"].items():
        active = mode in (name, "all")
        state = "on" if active else "off"
        prefix = f"Dust | {name} {state} | "
        require(report.startswith(prefix), report)
        rest = report[len(prefix):]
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
            counts[name] = values
    if mode == "profile":
        require("pending=0 failed=0 skipped=0" in data["stages"] and "\nterrain n=" in data["stages"],
                data["stages"])
    return counts


def check_round(rows):
    require(sorted(row["mode"] for row in rows) == sorted(MODES), "Missing or duplicated comparison case")
    reference = next(row for row in rows if row["mode"] == "fabric")
    counts = {}
    for row in rows:
        mode = row["mode"]
        counts[mode] = validate(mode, row)
        for field in ("terrain", "originals", "java", "arch"):
            require(row[field] == reference[field], f"{mode} differs from Fabric in {field}")
    for name in SWITCHES:
        require(counts[name][name] == counts["all"][name], f"Work count changed for {name}")


def run(runtime, mode, timeout):
    with tempfile.TemporaryDirectory(prefix="dust-compare-") as directory:
        root = Path(directory)
        mods = root / "mods"
        shutil.copytree(runtime / "mods", mods)
        shutil.copy2(runtime / "comparison.jar", mods)
        if mode != "fabric":
            shutil.copy2(runtime / "dust.jar", mods)
        command = ["java", "-XX:ActiveProcessorCount=3", "-Xms512m", "-Xmx1536m",
                   "-Dfabric-api.gametest", "-Dfabric-api.gametest.report-file=results.xml",
                   f"-Ddust.compare={mode}", "-cp", (runtime / "classpath.txt").read_text().strip(),
                   "net.fabricmc.loader.impl.launch.knot.KnotServer", "nogui"]
        log = root / "server.log"
        start = time.monotonic()
        try:
            with log.open("w") as stream:
                subprocess.run(command, cwd=root, stdout=stream, stderr=subprocess.STDOUT, timeout=timeout, check=True)
            check_xml(root / "results.xml")
            row = json.loads((root / "workload.json").read_text())
            validate(mode, row)
        except Exception:
            print(log.read_text(errors="replace")[-6000:])
            raise
        print(f"{mode:10} process {time.monotonic() - start:.1f}s, through flush {row['throughFlushNs']/1e6:.1f} ms",
              flush=True)
        return row


def summary(rounds):
    lines = ["## Fabric workload", "",
             f"Median milliseconds across {len(rounds)} run(s) per mode. Each process generates four fresh centers.",
             "Through flush includes all four requests, marker edits and the final save. Send covers 256 queue calls separately.",
             "", "| Mode | Generation | Flush | Through flush | CPU | GC | Send |",
             "| --- | ---: | ---: | ---: | ---: | ---: | ---: |"]
    for mode in MODES:
        rows = [row for group in rounds for row in group if row["mode"] == mode]
        metrics = [statistics.median(sum(r["generationNs"]) for r in rows) / 1e6]
        for field in ("flushNs", "throughFlushNs", "cpuNs", "gcMillis", "sendNs"):
            metrics.append(statistics.median(r[field] for r in rows) / (1 if field == "gcMillis" else 1e6))
        lines.append("| " + mode + " | " + " | ".join(f"{v:.2f}" for v in metrics) + " |")
    lines.extend(["", "Correctness checks passed. No timing threshold. This test has no connected players."])
    return "\n".join(lines) + "\n"


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--rounds", type=int, default=2, help="reverse order on alternate rounds")
    parser.add_argument("--timeout", type=int, default=300, help="seconds per JVM including shutdown")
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
            row = run(runtime, mode, args.timeout)
            (output / f"{index + 1:02}-{mode}.json").write_text(json.dumps(row, indent=2) + "\n")
            rows.append(row)
        check_round(rows)
        if rounds:
            require(rows[0]["terrain"] == rounds[0][0]["terrain"] and rows[0]["originals"] == rounds[0][0]["originals"],
                    "Terrain differs across rounds")
        rounds.append(rows)
    if args.profile:
        profile = run(runtime, "profile", args.timeout)
        require(all(profile[k] == rounds[0][0][k] for k in ("terrain", "originals")), "Profile changed terrain")
        (output / "profile.json").write_text(json.dumps(profile, indent=2) + "\n")
        print(profile["stages"])
    report = summary(rounds)
    report += f"\nDust JAR SHA-256: `{hashlib.sha256((runtime / 'dust.jar').read_bytes()).hexdigest()}`\n"
    (output / "summary.md").write_text(report)
    print(report)
    if "GITHUB_STEP_SUMMARY" in os.environ:
        with open(os.environ["GITHUB_STEP_SUMMARY"], "a") as stream:
            stream.write(report)


if __name__ == "__main__":
    main()
