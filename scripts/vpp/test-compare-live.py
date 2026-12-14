"""Synthetic comparison cases. No stream, device, or network access."""
import importlib.util
from pathlib import Path
import unittest

spec = importlib.util.spec_from_file_location("comparison", Path(__file__).with_name("compare-live.py"))
analysis = importlib.util.module_from_spec(spec)
spec.loader.exec_module(analysis)


def fixture(hz=50, route="ACTIVE"):
    result = dict(overlapping=True, windows=[], observations=[])
    for i in range(2):
        start = (i+1)*10**10
        result["observations"].append(dict(atNs=start, hz=str(hz), dst=[0, 0, 3840, 2160], hwc="DEVICE"))
        result["windows"].append(dict(
            startNs=start, endNs=start+10**10, intervals=10*hz, over30ms=0,
            intervalMs=dict.fromkeys(("min", "p50", "p95", "max"), 1000/hz),
            states=["PLAYING"], codec=["video/avc"], thermal=["NONE"], route=[route],
            source=["1920x1080"], surface=["3840x2160"], countersBracketing={"decoderDrops": i}))
    return result


class ComparisonTest(unittest.TestCase):
    def test_rate_combines_actual_durations_and_counts(self):
        before = fixture()
        early, late = before["windows"]
        early.update(intervals=450, over30ms=50)
        early["intervalMs"].update(p95=40, max=40)
        late["countersBracketing"]["decoderDrops"] = None
        result = analysis.compare(before, fixture(route="NATIVE_DIRECT"))
        self.assertEqual(result["state"], "MEASURED")
        self.assertFalse(result["allowSurfaceChange"])
        self.assertFalse(result["surfaceChanged"])
        self.assertIsNone(result["sameContent"])
        a = result["before"]
        self.assertEqual(a["intervalHz"], 47.5)
        self.assertEqual(a["worstWindowP95Ms"], 40)
        self.assertEqual(a["overOneAndHalfPeriods"], 50)
        self.assertEqual(a["decoderDropsBracketingByWindow"], [0, None])
        self.assertEqual(result["afterMinusBefore"]["intervalHz"], 2.5)

    def test_other_refresh_rates_do_not_reuse_30ms_counts(self):
        data = fixture(60)
        data["windows"][0]["intervalMs"].update(p95=26, max=29)
        result = analysis.summary(data)
        self.assertEqual(result["oneAndHalfPeriodsMs"], 25)
        self.assertEqual(result["p95OverOneAndHalfPeriods"], [True, False])
        self.assertIsNone(result["overOneAndHalfPeriods"])
        self.assertEqual(analysis.summary(fixture(60))["overOneAndHalfPeriods"], 0)

    def test_unstable_windows_are_rejected(self):
        for key, value in (("states", ["BUFFERING"]), ("codec", []), ("thermal", ["LIGHT"]),
                           ("route", ["NATIVE_DIRECT"]), ("source", ["640x480"]),
                           ("surface", ["1920x1080"]),
                           ("startNs", 20_000_000_001), ("over30ms", 50)):
            with self.subTest(key=key), self.assertRaises(ValueError):
                data = fixture()
                data["windows"][1][key] = value
                analysis.summary(data)

    def test_unstable_geometry_and_missing_history(self):
        for key, value in (("dst", [0, 0, 1920, 1080]), ("hz", 60), ("atNs", 99)):
            with self.subTest(key=key), self.assertRaises(ValueError):
                data = fixture()
                data["observations"][1][key] = value
                analysis.summary(data)
        with self.assertRaises(ValueError):
            analysis.summary(dict(fixture(), overlapping=False))

    def test_surface_change_requires_explicit_permission(self):
        after = fixture(route="NATIVE_DIRECT")
        for window in after["windows"]:
            window["surface"] = window["source"]
        with self.assertRaisesRegex(ValueError, "unmatched surface"):
            analysis.compare(fixture(), after)
        result = analysis.compare(fixture(), after, allow_surface_change=True)
        self.assertTrue(result["allowSurfaceChange"])
        self.assertTrue(result["surfaceChanged"])
        self.assertEqual(result["scope"], "video_layer_intervals_only")
        self.assertIsNone(result["opticalQuality"])
        for row in after["observations"]:
            row["dst"] = [0, 0, 1920, 1080]
        with self.assertRaisesRegex(ValueError, "unmatched destination"):
            analysis.compare(fixture(), after, allow_surface_change=True)

    def test_nearest_rank_p95_at_fractional_cutoff(self):
        # Both windows contain 10 seconds of 20 and 40 ms intervals.
        for n, over, p95 in ((477, 23, 20), (476, 24, 40)):
            with self.subTest(n=n):
                data = fixture()
                window = data["windows"][0]
                window.update(intervals=n, over30ms=over)
                window["intervalMs"].update(p95=p95, max=40)
                self.assertEqual(analysis.summary(data)["windowP95Ms"][0], p95)
                window["intervalMs"]["p95"] = 60 - p95
                with self.assertRaisesRegex(ValueError, "inconsistent long interval count"):
                    analysis.summary(data)

    def test_unmatched_reports_rejected(self):
        for key, value in (("source", ["3840x2160"]),
                           ("codec", ["video/hevc"]), ("thermal", ["SEVERE"])):
            with self.subTest(key=key), self.assertRaises(ValueError):
                data = fixture()
                for window in data["windows"]:
                    window[key] = value
                analysis.compare(fixture(), data, allow_surface_change=True)
        with self.assertRaises(ValueError):
            analysis.compare(fixture(60), fixture(), allow_surface_change=True)


if __name__ == "__main__":
    unittest.main()
