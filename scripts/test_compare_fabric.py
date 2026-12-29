"""Negative controls for the workload report. No Java installation required."""

from pathlib import Path
import tempfile
import unittest

import compare_fabric as compare


def sample(mode):
    counters = {}
    if mode != "fabric":
        for name in compare.SWITCHES:
            on = mode in (name, "all")
            state = "on" if on else "off"
            count = 10 if on else 0
            load = 2116 if on else 0
            stage = f"empty={load} inline={load} forwarded=0"
            fields = {
                "noise": f"plain={count} smeared={count} mismatches=0",
                "biomes": f"cells={count} blocks={count} mismatches=0",
                "loads": f"upgrade {stage} | parse {stage}",
                "selection": f"checked=0 mismatches=0 applied={320 if on else 0}",
            }
            counters[name] = f"Dust | {name} {state} | {fields[name]}"
    return dict(mode=mode, dust=mode != "fabric", terrain=dict.fromkeys(compare.ROUTE, "0" * 64),
                **dict.fromkeys(compare.ENVIRONMENT, "test"), drainInterval=2 if mode == "profile" else 4,
                chunks="generated=4 existing=0 unloaded=4 | region reads=4 empty=2116 writes=2116 recordBytes=12345",
                originals=[1, 2, 3, 4], readbacks=4, generationNs=[1, 2, 3, 4], drainNs=10, throughFlushNs=21,
                records=len(compare.EXPECTED), recordBytes=98765, batches=256, sendNs=5, counters=counters, gcMillis=0, cpuNs=30)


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

    def test_incomplete_drain_and_profiler_overflow(self):
        row = sample("off")
        row["chunks"] = row["chunks"].replace("writes=2116", "writes=113")
        with self.assertRaises(ValueError):
            compare.validate("off", row)
        profile = sample("profile")
        profile["execution"] = {"samples": 1, "worldgen": 0, "top": {}}
        profile["stages"] = "pending=0 failed=0 skipped=0\n" + "\n".join(
            f"{key} n={count} " for key, count in (("initial_load", 2116), ("terrain", 100),
                                                   ("full", 4), ("save_request", 2116), ("region_write", 2116)))
        compare.validate("profile", profile)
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
