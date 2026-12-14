"""Offline tests with synthetic 10-second windows, no device or channel identifiers."""
from pathlib import Path
import runpy
import unittest

afr = runpy.run_path(str(Path(__file__).with_name("check-afr.py")))
compare = afr["compare"]
BASE = afr["BASE_SHA256"]
SIGNED = "c"*64


def capture(base=False, hz=50):
    report = dict(apkSha256=BASE if base else SIGNED, sourceFps=50 if base else None,
                  overlapping=True, windows=[], observations=[])
    for i in range(3):
        start = (i+1)*10**10
        report["observations"].append(dict(atNs=start, hz=str(hz), dst=[0, 0, 3840, 2160]))
        report["windows"].append(dict(
            startNs=start, endNs=start+10**10, intervals=490 if base else 500,
            over30ms=10 if base else 0, intervalMs=dict(min=20, p50=20, p95=20, max=40 if base else 20),
            states=["PLAYING"], codec=["video/avc"], thermal=["NONE"], route=["ACTIVE"],
            source=["1280x720"], surface=["3840x2160"], countersBracketing={"decoderDrops": int(base)}))
    return report


def logs(size=25):
    return [dict(run=4, seq=i+7, origin="PTS", fps=50.0, hz=50.0, drops=0, match="EXACT",
                 issued=0.0, elapsed=125_000+i*1100) for i in range(size)]


class AfrTest(unittest.TestCase):
    def test_improvement_without_new_refresh_message(self):
        result = compare(capture(True, 60), capture(), logs(), SIGNED)
        self.assertEqual(result["state"], "IMPROVED")
        self.assertEqual(result["before"]["over30ms"], 30)
        self.assertEqual(result["after"]["over30ms"], 0)
        self.assertEqual(result["afr"]["selectorInputs"], 0)
        self.assertIsNone(result["opticalQuality"])

    def test_warmup_then_valid_multiple(self):
        rows = logs(30)
        for row in rows[:5]:
            row.update(origin="WAIT", match="UNKNOWN", drops=-1)
        for row in rows[5:]:
            row.update(origin="FORMAT", match="EXACT", hz=100)
        rows[5]["issued"] = 50
        result = compare(capture(True), dict(capture(hz=100), sourceFps=50), rows, SIGNED)
        self.assertEqual(result["afr"]["selectorInputs"], 1)
        self.assertEqual(result["afr"]["checkedSamples"], 25)

    def test_baseline_and_hashes(self):
        for before, after, sha in (
                (capture(), capture(), SIGNED), (capture(True), capture(True), BASE),
                (capture(True), capture(), "d"*64), (capture(True), dict(capture(), apkSha256="x"), "x"),
                (dict(capture(True), sourceFps=None), capture(), SIGNED),
                (capture(True), dict(capture(), sourceFps=25), SIGNED),
                (dict(capture(True), sourceFps=25), dict(capture(), sourceFps=25), SIGNED),
                (dict(capture(True), overlapping=False), capture(), SIGNED),
                (capture(True), dict(capture(), windows=capture()["windows"][:2]), SIGNED),
                (capture(True), capture(hz=60), SIGNED),
                (dict(capture(), apkSha256=BASE, sourceFps=50), capture(), SIGNED)):
            with self.subTest(), self.assertRaises(ValueError):
                compare(before, after, logs(), sha)

    def test_steady_records_required(self):
        for changes in (dict(run=5), dict(seq=100), dict(elapsed=160_000), dict(fps=25),
                        dict(origin="WAIT"), dict(origin="FORMAT"), dict(hz=60),
                        dict(match="MISMATCH"), dict(match="UNKNOWN"), dict(match="TWIN"),
                        dict(issued=25), dict(drops=1), dict(drops=-1), dict(drops=False)):
            with self.subTest(changes=changes), self.assertRaises(ValueError):
                rows = logs(30)
                rows[15].update(changes)
                compare(capture(True), capture(), rows, SIGNED)
        for rows in (logs(24), None, logs(24)+[{}], [dict(r, match="TWIN") for r in logs()]):
            with self.assertRaises(ValueError):
                compare(capture(True), capture(), rows, SIGNED)

    def test_same_signal_and_drop_free_playback(self):
        for change in (dict(source=["1920x1080"]), dict(codec=["video/hevc"]),
                       dict(route=["NATIVE_DIRECT"]), dict(thermal=["LIGHT"]),
                       dict(intervals=480), dict(countersBracketing={}),
                       dict(countersBracketing={"decoderDrops": 1}),
                       dict(over30ms=1, intervals=499, intervalMs=dict(min=20,p50=20,p95=20,max=40))):
            with self.subTest(change=change), self.assertRaises(ValueError):
                after = capture()
                for w in after["windows"]:
                    w.update(change)
                compare(capture(True), after, logs(), SIGNED)
        before = capture(True)
        del before["windows"][1]["countersBracketing"]
        with self.assertRaises(ValueError):
            compare(before, capture(), logs(), SIGNED)


if __name__ == "__main__":
    unittest.main()
