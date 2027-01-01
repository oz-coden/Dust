"""Negative controls for the workload report. No Java installation required."""

from pathlib import Path
import tempfile
import unittest

import compare_fabric as compare


def sample(mode):
    counters = {}
    if mode != "fabric":
        for name in compare.CONTROLS:
            on = mode in (name, "all")
            checking = mode == "verify" and name in ("palettes", "uniform", "blend", "paths", "walk", "goals", "contacts", "collisions", "items", "candidates", "slots")
            state = "verify" if checking else "on" if on else "off"
            count = 10 if on else 0
            load = 2116 if on else 0
            stage = f"empty={load} inline={load} forwarded=0"
            packed = 11391 if mode == "all" else 99711
            fields = {
                "uniform": f"checked={packed if checking else 0} skipped={packed if on else 0} mismatches=0",
                "goals": "passes=0 locks=0 fallback=0 mismatches=0",
                "contacts": "scans=0 still=0 fallback=0 mismatches=0",
                "items": "checks=0 clear=0 fallback=0 mismatches=0",
                "candidates": "sections=0 entries=0 fallback=0 mismatches=0",
                "collisions": "checks=0 shifts=0 fallback=0 mismatches=0",
                "slots": "checked=0 empty=0 fallback=0 mismatches=0",
                "walk": "columns=0 cells=0 fallback=0 mismatches=0",
                "paths": "paths=0 nodes=0 fallback=0 mismatches=0",
                "ranges": f"grid3={4 if on else 0} grid5=0 fallback=0",
                "blend": "volumes=0 skipped=0 mismatches=0",
                "noise": f"plain={count} smeared={count} mismatches=0",
                "biomes": f"cells={count} blocks={count} mismatches=0",
                "loads": f"upgrade {stage} | parse {stage}",
                "palettes": f"checked={88320 if checking else 0} reused={88320 if on else 0} mismatches=0",
                "selection": f"checked=0 mismatches=0 applied={320 if on else 0}",
            }
            counters[name] = f"Dust | {name} {state} | {fields[name]}"
    return dict(mode=mode, structures=False, dust=mode != "fabric", terrain=dict.fromkeys(compare.ROUTE, "0" * 64),
                **dict.fromkeys(compare.ENVIRONMENT, "test"), drainInterval=2 if mode == "profile" else 4,
                chunks="generated=4 existing=0 unloaded=4 | region reads=4 empty=2116 writes=2116 recordBytes=12345",
                originals=[1, 2, 3, 4], readbacks=4, generationNs=[1, 2, 3, 4], drainNs=10, throughFlushNs=21,
                records=len(compare.EXPECTED), recordBytes=98765, batches=256, sendNs=5, counters=counters, gcMillis=0, gcPausesMs=[], allocatedBytes=900, serverAllocatedBytes=500, cpuNs=30)


class ComparisonTests(unittest.TestCase):
    def setUp(self):
        self.rows = [sample(mode) for mode in compare.MODES]

    def test_counterbalanced_order_and_no_speed_gate(self):
        self.assertEqual(compare.order(0), compare.order(1)[::-1])
        self.assertNotEqual(compare.order(0), compare.order(2))
        self.rows[-1]["throughFlushNs"] = 9999999
        compare.check_round(self.rows[::-1])
        self.assertIn("| all |", compare.summary([self.rows]))

    def test_baseline_must_exclude_dust(self):
        self.rows[0]["dust"] = True
        with self.assertRaises(ValueError):
            compare.check_round(self.rows)

    def test_work_and_terrain_must_match(self):
        for field, value in (("readbacks", 3), ("originals", [0] * 4), ("batches", 255),
                             ("throughFlushNs", 19), ("terrain", dict.fromkeys(compare.ROUTE, "1" * 64))):
            with self.subTest(field=field), self.assertRaises(ValueError):
                compare.check_round([*self.rows[:-1], {**self.rows[-1], field: value}])
        with self.assertRaises(ValueError):
            compare.check_round([*self.rows[:-1], self.rows[0]])

    def test_inactive_mismatched_or_different_work(self):
        counters = self.rows[-1]["counters"]
        original = counters["noise"]
        for bad in ("plain=0", "plain=9", "mismatches=1"):
            with self.subTest(bad=bad), self.assertRaises(ValueError):
                counters["noise"] = original.replace("mismatches=0" if bad.startswith("mismatches") else "plain=10", bad)
                compare.check_round(self.rows)

    def test_uniform_work_including_overlapping_shortcuts(self):
        row = sample("verify")
        compare.validate("verify", row)
        for report in ("checked=1 skipped=0 mismatches=0", "checked=99711 skipped=0 mismatches=1",
                       "checked=99711 skipped=1 mismatches=0"):
            row["counters"]["uniform"] = "Dust | uniform verify | " + report
            with self.assertRaises(ValueError):
                compare.validate("verify", row)
        self.rows[-1]["counters"]["uniform"] = "Dust | uniform on | checked=0 skipped=11390 mismatches=0"
        with self.assertRaises(ValueError):
            compare.check_round(self.rows)

    def test_resource_counters(self):
        lines = ["[9ms] GC(1) Pause Young 20M->10M(40M) 9.000ms",
                 "[10ms] GC(2) Pause Remark 20M->10M(40M) 0.125ms",
                 "[14ms] GC(2) Concurrent Mark Cycle 10.102ms",
                 "[20ms] GC(3) Pause Young (Normal) 20M->10M(40M) 10.002ms",
                 "[21ms] GC(4) Pause Cleanup 0.003ms"]
        self.assertEqual(compare.gc_pauses(lines, 10, 20), [0.125, 10.002])
        with self.assertRaises(ValueError):
            compare.gc_pauses(["[3ms] GC(1) Pause unknown"], 0, 5)
        for field, value in (("allocatedBytes", 499), ("serverAllocatedBytes", 0), ("gcPausesMs", [-1])):
            with self.assertRaises(ValueError):
                compare.validate("off", {**sample("off"), field: value})

    def test_palette_verification_and_work(self):
        row = sample("verify")
        compare.validate("verify", row)
        for report in ("checked=88319 reused=0 mismatches=0", "checked=88320 reused=1 mismatches=0",
                       "checked=88320 reused=0 mismatches=1"):
            row["counters"]["palettes"] = "Dust | palettes verify | " + report
            with self.assertRaises(ValueError):
                compare.validate("verify", row)
        row = sample("palettes")
        row["counters"]["palettes"] = "Dust | palettes on | checked=0 reused=88319 mismatches=0"
        with self.assertRaises(ValueError):
            compare.validate("palettes", row)

    def test_ranges_require_matching_group_counts_and_original_fallback(self):
        compare.check_round(self.rows)
        for bad in ("grid3=0 grid5=0 fallback=0", "grid3=4 grid5=1 fallback=0", "grid3=4 grid5=0 fallback=1"):
            self.rows[-1]["counters"]["ranges"] = "Dust | ranges on | " + bad
            with self.assertRaises(ValueError):
                compare.check_round(self.rows)
        row = sample("off")
        row["counters"]["ranges"] = "Dust | ranges off | grid3=1 grid5=0 fallback=0"
        with self.assertRaises(ValueError):
            compare.validate("off", row)

    def test_empty_world_cannot_claim_mob_work(self):
        for field in ("sections", "entries", "fallback", "mismatches"):
            row = sample("verify")
            row["counters"]["candidates"] = row["counters"]["candidates"].replace(f"{field}=0", f"{field}=1")
            with self.assertRaises(ValueError):
                compare.validate("verify", row)
        for field in ("checks", "clear", "fallback", "mismatches"):
            row = sample("verify")
            row["counters"]["items"] = row["counters"]["items"].replace(f"{field}=0", f"{field}=1")
            with self.assertRaises(ValueError):
                compare.validate("verify", row)
        for field in ("checked", "empty", "fallback", "mismatches"):
            row = sample("verify")
            row["counters"]["slots"] = row["counters"]["slots"].replace(f"{field}=0", f"{field}=1")
            with self.assertRaises(ValueError):
                compare.validate("verify", row)
        for field in ("checks", "shifts", "fallback", "mismatches"):
            row = sample("verify")
            row["counters"]["collisions"] = row["counters"]["collisions"].replace(f"{field}=0", f"{field}=1")
            with self.assertRaises(ValueError):
                compare.validate("verify", row)
        for field in ("scans", "still", "fallback", "mismatches"):
            row = sample("all")
            row["counters"]["contacts"] = row["counters"]["contacts"].replace(f"{field}=0", f"{field}=1")
            with self.assertRaises(ValueError):
                compare.validate("all", row)
        for field in ("passes", "locks", "fallback", "mismatches"):
            row = sample("all")
            row["counters"]["goals"] = row["counters"]["goals"].replace(f"{field}=0", f"{field}=1")
            with self.assertRaises(ValueError):
                compare.validate("all", row)
        for field in ("columns", "cells", "fallback", "mismatches"):
            row = sample("verify")
            row["counters"]["walk"] = row["counters"]["walk"].replace(f"{field}=0", f"{field}=1")
            with self.assertRaises(ValueError):
                compare.validate("verify", row)
        for bad in ("paths=1 nodes=3 fallback=0 mismatches=0", "paths=0 nodes=0 fallback=0 mismatches=1"):
            row = sample("all")
            row["counters"]["paths"] = f"Dust | paths on | {bad}"
            with self.subTest(bad=bad), self.assertRaises(ValueError):
                compare.validate("all", row)

    def test_blend_requires_matching_work_on_natural_terrain(self):
        for row in self.rows:
            row["structures"] = True
            if row["mode"] in ("all", "blend"):
                row["counters"]["blend"] = "Dust | blend on | volumes=10 skipped=39 mismatches=0"
        compare.check_round(self.rows)
        for bad in ("volumes=0 skipped=0 mismatches=0", "volumes=10 skipped=39 mismatches=1",
                    "volumes=10 skipped=40 mismatches=0", "volumes=101 skipped=39 mismatches=0"):
            self.rows[-1]["counters"]["blend"] = "Dust | blend on | " + bad
            with self.assertRaises(ValueError):
                compare.check_round(self.rows)

    def test_blend_verification_must_run_and_report_zero_mismatches(self):
        row = sample("verify")
        row["structures"] = True
        with self.assertRaises(ValueError):
            compare.validate("verify", row)
        row["counters"]["blend"] = "Dust | blend verify | volumes=1 skipped=9 mismatches=0"
        compare.validate("verify", row)
        row["counters"]["blend"] = "Dust | blend verify | volumes=1 skipped=9 mismatches=1"
        with self.assertRaises(ValueError):
            compare.validate("verify", row)

    def test_save_audit_and_restart(self):
        import check_saves as saves
        row = sample("palettes")
        row.update(structures=True, audit=dict(stages={"minecraft:structure_starts": 1920, "minecraft:full": 4,
                                                      "minecraft:other": 192}, earlyShapes=2, largestGroup=1919,
                                               earlyStarts=1, starts=2, references=1, contents="a"*64,
                                               stableContents="c"*64, sections="b"*64))
        cold = {**row, "mode": "fabric", "dust": False}
        saves.check_audit(row, True)
        saves.check_reopen(row, cold)
        saves.compare(row, cold)
        saves.compare(row, {**cold, "audit": {**row["audit"], "contents": "d" * 64}})
        with self.assertRaises(ValueError):
            saves.compare(row, {**cold, "audit": {**row["audit"], "stableContents": "d" * 64}})
        for change in ({"earlyStarts": 0}, {"largestGroup": 1920}, {"stages": {"minecraft:full": 4}},
                       {"contents": ""}, {"stableContents": ""}, {"sections": "z" * 64}):
            with self.subTest(change=change), self.assertRaises(ValueError):
                saves.check_audit({**row, "audit": {**row["audit"], **change}}, True)
        for change in ({"dust": True}, {"mode": "all"}, {"structures": False}, {"terrain": {}},
                       {"audit": {**row["audit"], "contents": "f" * 64}}):
            with self.subTest(change=change), self.assertRaises(ValueError):
                saves.check_reopen(row, {**cold, **change})
        with self.assertRaises(ValueError):
            saves.compare(row, {**cold, "audit": {**row["audit"], "sections": "e" * 64}})

    def test_incomplete_drain_and_profiler_overflow(self):
        row = sample("off")
        row["chunks"] = row["chunks"].replace("writes=2116", "writes=113")
        with self.assertRaises(ValueError):
            compare.validate("off", row)
        profile = sample("profile")
        allocations = {"samples": 2, "excluded": 1, "weight": 2000, "top": {"site": 1500}}
        profile["execution"] = {"samples": 1, "worldgen": 0, "top": {}, "allocations": allocations}
        profile["stages"] = "pending=0 failed=0 skipped=0\n" + "\n".join(
            f"{key} n={count} " for key, count in (("initial_load", 2116), ("terrain", 100),
                                                   ("full", 4), ("save_request", 2116), ("region_write", 2116)))
        compare.validate("profile", profile)
        for change in ({"samples": 0}, {"weight": 1400}, {"excluded": -1}, {"top": {"site": -1}}):
            with self.subTest(change=change), self.assertRaises(ValueError):
                execution = {**profile["execution"], "allocations": {**allocations, **change}}
                compare.validate("profile", {**profile, "execution": execution})
        profile["stages"] = profile["stages"].replace("skipped=0", "skipped=67")
        with self.assertRaises(ValueError):
            compare.validate("profile", profile)

    def test_bad_region_location_and_missing_neighbors(self):
        with tempfile.TemporaryDirectory() as directory:
            folder = Path(directory)
            with self.assertRaises(ValueError):
                compare.check_regions(folder)
            path = folder / "r.0.0.mca"
            path.write_bytes(bytes([0, 0, 1, 1]) + bytes(8192))
            with self.assertRaisesRegex(ValueError, "Invalid location"):
                compare.check_regions(folder)

    def test_missing_skipped_and_failed_reports(self):
        with tempfile.TemporaryDirectory() as directory:
            path = Path(directory) / "tests.xml"
            for name, child in [("minecraft:always_pass", ""), (compare.TEST, "<skipped/>"),
                                (compare.TEST, "<failure/>"), (compare.TEST, "<error/>")]:
                path.write_text(f'<testsuite><testcase name="{name}">{child}</testcase></testsuite>')
                with self.assertRaises(ValueError):
                    compare.check_xml(path)


if __name__ == "__main__":
    unittest.main()
