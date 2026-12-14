import json
import unittest
from pathlib import Path
from unittest.mock import patch

import reference

ROOT = Path(__file__).resolve().parents[2]


class ReferenceTest(unittest.TestCase):
    def test_exact_binary_and_declared_rate(self):
        def shell(cmd):
            if cmd.startswith("pm path"):
                return "package:/data/app/example/base.apk"
            if cmd.startswith("sha256sum"):
                return "a"*64 + "  /data/app/example/base.apk"
            if cmd.startswith("pidof"):
                return "4711"
            return "sourceFps=50.0 requestHz=50 beforeHz=59.94"
        with patch.object(reference, "measure", return_value={}):
            self.assertEqual(reference.bound_measurement(shell, 3),
                             dict(apkSha256="a"*64, sourceFps=50))
            with patch.object(reference, "installed_hash", side_effect=["a"*64, "b"*64]):
                with self.assertRaises(ValueError):
                    reference.bound_measurement(shell, 3)
        self.assertIsNone(reference.refresh_record(lambda _: "sourceFps=25 sourceFps=50", "3")[1])
        with self.assertRaises(ValueError):
            reference.installed_hash(lambda _: "package:/data/app/x/base.apk\npackage:/data/app/y/split.apk")

    def test_reference_and_app_agree(self):
        model = json.loads((ROOT / "docs/vpp/referencia-4k.json").read_bytes())
        code = (ROOT / "app/src/main/kotlin/com/hfrc/ottnavigator/uhdextreme/uhd/vpp/CrystalPolicy.kt").read_text()
        self.assertIn('MODEL_ID = "' + model["id"] + '"', code)
        self.assertIn("MODEL_HZ = 50", code)
        self.assertIn("MODEL_DROPS = 0L", code)
        self.assertTrue(model["overlapping"])
        self.assertEqual(len(model["observations"]), 30)
        for row in model["observations"]:
            self.assertEqual(row["hwc"], "DEVICE")
            self.assertEqual(float(row["hz"]), 50)
            self.assertEqual(list(map(float, row["src"])), [0, 0, 3840, 2160])
            self.assertEqual(list(map(int, row["dst"])), [0, 0, 3840, 2160])
        self.assertEqual(len(model["windows"]), 3)
        last = None
        for w in model["windows"]:
            if last is not None:
                self.assertEqual(w["startNs"], last)
            last = w["endNs"]
            self.assertEqual(w["intervals"], 500)
            self.assertAlmostEqual(w["hz"], 50, places=2)
            self.assertEqual(w["over30ms"], 0)
            self.assertEqual(w["countersBracketing"]["decoderDrops"], 0)
            self.assertEqual(w["source"], ["3840x2160"])
            self.assertEqual(w["surface"], ["3840x2160"])
            self.assertEqual(w["codec"], ["video/hevc"])
        self.assertIsNone(model["opticalQuality"])

    def synthetic(self, gap=False, reset=False, vpp=None, refresh="", detail=False, batched=False):
        step = 100 if not gap else 200
        latest = 0
        def shell(cmd):
            nonlocal latest
            if cmd.startswith("pm path"):
                return "package:/data/app/example/base.apk"
            if cmd.startswith("sha256sum"):
                return "a"*64 + "  /data/app/example/base.apk"
            if cmd.startswith("pidof"):
                return "123"
            if "--list" in cmd:
                return f"SurfaceView[{reference.PACKAGE}/{reference.PACKAGE}.MainActivity](BLAST)#123"
            if "--latency" in cmd:
                end = latest
                latest += step
                return "\n".join(f"0 {10**11 + i*10**7} 0" for i in range(end-126, end+1))
            if "grep" in cmd:
                return "| name | DEVICE | 0 | 0 0 3840 2160 | 0 0 3840 2160 | 100.0 |"
            if "UHDREFRESH:I" in cmd:
                return refresh
            if "UHDVPP:I" in cmd:
                self.assertIn("-v monotonic --pid=123 -s UHDVPP:I", cmd)
                return vpp
            if "logcat" in cmd and vpp is not None:
                rows = []
                for t in range(99, 132):
                    rows.append(f"{t}.000000001 123 124 I UHDPROGRESS: decoderDrops=0 source=1280x720 "
                                f"surface=3840x2160 route=ACTIVE frames={t*50} positionMs={t*1000}")
                    rows.append(f'{t}.0 123 124 I UHDSTATS: {{"codecMime":"video/avc","playerState":"PLAYING","thermalStatus":"NONE"}}')
                return "\n".join(rows)
            if "logcat" in cmd:
                drops = 1 if reset else 2
                return f"99.5 I UHDPROGRESS: decoderDrops=2\n110.5 I UHDPROGRESS: decoderDrops={drops}\n"
            raise AssertionError(cmd)
        def snapshots(layer):
            self.assertTrue(layer.endswith("#123"))
            for _ in range(38):
                yield shell("--latency").splitlines(), shell("grep")
        with patch.object(reference.time, "sleep"):
            if vpp is not None:
                return reference.bound_measurement(shell, 3, detail=detail, batch=snapshots if batched else None)
            return reference.measure(shell, 2)["windows"]

    def test_identical_batched_history(self):
        a = self.synthetic(vpp="", detail=True)
        b = self.synthetic(vpp="", detail=True, batched=True)
        self.assertEqual(a["windows"], b["windows"])
        self.assertEqual(a["observations"], b["observations"])
        self.assertFalse(self.synthetic(vpp="", gap=True, detail=True, batched=True)["overlapping"])

    def test_detailed_intervals_and_shared_progress_boundaries(self):
        plain = self.synthetic(vpp="")["windows"][0]
        self.assertNotIn("intervalsNs", plain)
        self.assertNotIn("p99", plain["intervalMs"])
        self.assertNotIn("progressDeltas", plain)
        report = self.synthetic(vpp="", detail=True)
        self.assertIsNone(report["sourceFps"])
        a, b, c = report["windows"]
        for w in (a, b, c):
            self.assertEqual(w["intervalsNs"], [10_000_000]*1000)
            self.assertEqual(sum(w["intervalsNs"]), w["endNs"]-w["startNs"])
            self.assertEqual(w["intervalMs"]["p99"], 10)
            self.assertEqual(len(w["progressDeltas"]), 11)
        self.assertEqual(a["progressDeltas"][-1], b["progressDeltas"][0])
        self.assertEqual(b["progressDeltas"][-1], c["progressDeltas"][0])
        self.assertEqual(a["progressDeltas"][0], dict(startNs=99_000_000_001, endNs=100_000_000_001,
                         durationMs=1000, source="1280x720", frames=50, positionMs=1000, decoderDrops=0))

    def test_progress_requires_comparable_counters(self):
        row = dict(source="1920x1080", frames="100", positionMs="9000", decoderDrops="3")
        second = dict(row, frames="150", positionMs="10000", decoderDrops="5", droppedFrames="91")
        def pair(ms, value):
            return reference.progress_deltas([(0, row), (ms*10**6, value)], 0, 3*10**9)[0]
        self.assertEqual(pair(2499, second)["decoderDrops"], 2)
        for ms, value in ((2500, second), (1000, dict(second, source="1280x720")),
                          (1000, dict(second, decoderDrops="1")), (1000, dict(second, decoderDrops="N_D"))):
            with self.subTest(ms=ms, row=value):
                self.assertIsNone(pair(ms, value)["decoderDrops"])
        del second["decoderDrops"]
        self.assertIsNone(pair(1000, second)["decoderDrops"])
        self.assertEqual(pair(1000, second)["frames"], 50)
        self.assertIsNone(reference.progress_deltas([(0, row), (10, second)], 10, 30))
        self.assertIsNone(reference.progress_deltas([], 10, 30))

    def bridge(self, change=None, skip=(), missing=None):
        # Other runs, including a row exactly on the end boundary, cannot supply evidence.
        rows = ["99.999999 123 124 I UHDVPP: {}", "130.000 123 124 I UHDVPP: {}",
                "104.100 456 457 I UHDVPP: {}", "103.100 123 124 I UHDVPP: capabilities=N_D"]
        for i in range(30):
            if i in skip:
                continue
            row = dict(run=7, sequence=100+i, color="SDR", sourceFps=50.0, rateOrigin="PTS",
                       mime="video/avc", source_size="1280x720", presented_size="3840x2160",
                       drawsWithGain=2 if i % 2 == 0 else 0, bindFailures=0, extra="DO_NOT_COPY")
            if change:
                row.update(change(i))
            if missing and i == 15:
                del row[missing]
            rows.append(f"{100+i}.000 123 124 I UHDVPP  : " + json.dumps(row))
        return "\n".join(rows)

    def test_bridge_uses_pid_and_three_real_windows_only(self):
        report = self.synthetic(vpp=self.bridge())
        self.assertEqual(report["sourceFps"], 50)
        self.assertIs(report["hdr"], False)
        self.assertEqual([w["run"] for w in report["windows"]], [7, 7, 7])
        self.assertEqual(report["vpp"], dict(run=7, rateOrigin="PTS", firstSequence=100,
                         lastSequence=129, samples=30, samplesWithGain=15, windowSamplesWithGain=[5, 5, 5],
                         drawsWithGain=30, bindFailures=0))
        self.assertNotIn("DO_NOT_COPY", json.dumps(report))

    def test_legacy_or_mismatched_rate(self):
        old = self.synthetic(vpp="", refresh="sourceFps=25")
        self.assertIsNone(old["vpp"])
        self.assertIsNone(old["hdr"])
        self.assertEqual(old["sourceFps"], 25)
        self.assertIsNone(self.synthetic(vpp=self.bridge(), refresh="sourceFps=25")["sourceFps"])
        formatted = self.bridge(lambda i: dict(rateOrigin="FORMAT", color="HDR"))
        report = self.synthetic(vpp=formatted, refresh="sourceFps=50")
        self.assertIs(report["hdr"], True)
        self.assertEqual(report["vpp"]["rateOrigin"], "FORMAT")

    def test_bridge_gaps_bad_rows_or_different_runs_are_unknown(self):
        for patch_row in (dict(run=8), dict(sequence=121), dict(source_size="1920x1080"),
                          dict(presented_size="1280x720"), dict(mime="video/hevc"),
                          dict(color="UNKNOWN"), dict(color="DV"), dict(sourceFps=25),
                          dict(rateOrigin="FORMAT"), dict(bindFailures=False), dict(drawsWithGain=-1)):
            with self.subTest(change=patch_row):
                raw = self.bridge(lambda i: patch_row if i == 19 else {})
                self.assertIsNone(self.synthetic(vpp=raw)["vpp"])
        for key in ("run", "sequence", "color", "sourceFps", "rateOrigin", "source_size",
                    "presented_size", "mime", "drawsWithGain", "bindFailures"):
            with self.subTest(missing=key):
                self.assertIsNone(self.synthetic(vpp=self.bridge(missing=key))["vpp"])
        for raw in (self.bridge(skip=(15,)), self.bridge(skip=(0, 1)), self.bridge(skip=(29,)),
                    self.bridge().replace("115.000", "115.600"),
                    self.bridge() + "\n129.500 123 124 W UHDVPP: sample=N_D"):
            with self.subTest():
                self.assertIsNone(self.synthetic(vpp=raw)["vpp"])

    def test_gain_is_recorded_per_window_and_failures_are_summed(self):
        raw = self.bridge(lambda i: dict(drawsWithGain=int(not 10 <= i < 20), bindFailures=i % 2))
        vpp = self.synthetic(vpp=raw)["vpp"]
        self.assertEqual(vpp["windowSamplesWithGain"], [10, 0, 10])
        self.assertEqual(vpp["samplesWithGain"], 20)
        self.assertEqual(vpp["bindFailures"], 15)

    def test_overlapping_reads_are_deduplicated(self):
        a, b = self.synthetic()
        self.assertEqual([a["intervals"], b["intervals"]], [1000, 1000])
        self.assertEqual(a["endNs"], b["startNs"])
        self.assertEqual(a["countersBracketing"]["decoderDrops"], 0)
        self.assertIsNone(b["countersBracketing"]["decoderDrops"])

    def test_unknown_on_lost_history_or_counter_reset(self):
        self.assertEqual(self.synthetic(gap=True), [{"state": "N_D"}] * 2)
        self.assertIsNone(self.synthetic(reset=True)[0]["countersBracketing"]["decoderDrops"])

    def test_no_process_is_not_success(self):
        with self.assertRaises(ValueError):
            reference.measure(lambda _: "", 1)


if __name__ == "__main__":
    unittest.main()
