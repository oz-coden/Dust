"""Inspect closed terrain and verify that a fresh Fabric JVM can read it without Dust."""

import json
import os
from pathlib import Path
import re
import shutil
import tempfile

from compare_fabric import BUILD, DIMENSION, INVARIANTS, ROUTE, launch, require


def check_audit(row, structures):
    report = row["audit"]
    stages = report["stages"]
    require(row["structures"] is structures, "Wrong structure switch")
    require(all(isinstance(n, int) and n > 0 for n in stages.values())
            and sum(stages.values()) == 2116 and stages["minecraft:full"] == len(ROUTE), "Incomplete scan")
    early = stages["minecraft:structure_starts"]
    require(0 < report["earlyShapes"] <= early and 0 < report["largestGroup"] <= early
            and report["earlyShapes"] - 1 + report["largestGroup"] <= early, "Invalid group sizes")
    for field in ("contents", "stableContents", "sections"):
        require(re.fullmatch("[0-9a-f]{64}", report[field]), "Invalid digest")
    require(0 <= report["earlyStarts"] <= report["starts"], "Invalid starts")
    if structures:
        require(report["earlyStarts"] > 0, "No valid structure start among the early neighbors")
    else:
        require(report["starts"] == report["references"] == 0, "Unexpected structures")


def check_reopen(row, reopened):
    require(reopened["mode"] == "fabric" and reopened["dust"] is False, "Dust present after restart")
    require(reopened["structures"] is row["structures"], "Changed world options")
    require(reopened["audit"] == row["audit"], "Saved neighbor data changed after restart")
    require(reopened["terrain"] == row["terrain"], "Loaded terrain changed after restart")


def compare(reference, row):
    require(all(row[k] == reference[k] for k in INVARIANTS), "Different centers or environment")
    for field in ("stages", "starts", "earlyStarts", "references", "sections", "stableContents"):
        require(row["audit"][field] == reference["audit"][field], f"Different {field} across writers")


def run(mode, structures, reopen):
    runtime = BUILD / "runtime"
    with tempfile.TemporaryDirectory(prefix="dust-writer-") as w:
        writer = Path(w)
        row = launch(runtime, writer, mode, 300, structures=structures, audit=True)
        if mode in ("all", "verify"):
            state = "on" if mode == "all" else "verify"
            require(re.fullmatch(rf"Dust [|] packing {state} [|] sections=[1-9][0-9]* reused=[0-9]+ "
                                 r"fallback=0 mismatches=0", row["packing"]), row["packing"])
            print(row["packing"], flush=True)
            require(re.fullmatch(rf"Dust [|] ores {state} [|] scans=[1-9][0-9]* reused=[1-9][0-9]* "
                                 r"fallback=[0-9]+ mismatches=0", row["ores"]), row["ores"])
            print(row["ores"], flush=True)
        print(json.dumps(row["audit"]), flush=True)
        check_audit(row, structures)
        if reopen:
            with tempfile.TemporaryDirectory(prefix="dust-reader-") as r:
                reader = Path(r)
                shutil.copytree(writer / DIMENSION, reader / DIMENSION)
                cold = launch(runtime, reader, "fabric", 300, structures=structures, reopen=True)
                check_reopen(row, cold)
                row["reopened"] = cold
        return row


def main():
    output = Path(tempfile.mkdtemp(prefix="saves-", dir=BUILD))
    print(f"Report directory: {output}", flush=True)
    rows = {"no-structures": run("fabric", False, False),
            "fabric": run("fabric", True, True),
            "verify": run("verify", True, False),
            "palettes": run("palettes", True, True),
            "all": run("all", True, True)}
    for name in ("verify", "palettes", "all"):
        compare(rows["fabric"], rows[name])
    lines = ["## Saved terrain", "",
             "Seed 0, four fresh centers, 2,116 records excluding warm-up. The group excludes only xPos and zPos.",
             "Across writers only the root LastUpdate long value is normalized. The cold read also checks the original value.",
             "The cold reader runs without Dust and compares all records before loading the four edited centers.", "",
             "| Writer | Structures | Early chunks | Largest equal group | Early starts | All starts | Cold read |",
             "| --- | --- | ---: | ---: | ---: | ---: | --- |"]
    for name, row in rows.items():
        audit = row["audit"]
        early = audit["stages"]["minecraft:structure_starts"]
        cold = "Passed" if "reopened" in row else "Skipped"
        lines.append(f"| {name} | {row['structures']} | {early} | {audit['largestGroup']} | "
                     f"{audit['earlyStarts']} | {audit['starts']} | {cold} |")
        (output / f"{name}.json").write_text(json.dumps(row, indent=2) + "\n")
    summary = "\n".join(lines) + "\n"
    print(summary)
    (output / "summary.md").write_text(summary)
    if "GITHUB_STEP_SUMMARY" in os.environ:
        with open(os.environ["GITHUB_STEP_SUMMARY"], "a") as stream:
            stream.write(summary)


if __name__ == "__main__":
    main()
