"""Synthetic data only. These are tests of the analyzer, never panel evidence."""
import unittest
import json
from bind import bind
from itertools import product
from matrix import analyze


def fixture(trial=1, client=(0, 1, 2, 5)):
    rows = []
    for k, (size, mode) in enumerate(product(("1920x1080", "3840x2160"), ("GL", "DIRECT"))):
        rows.append({
            "trial": trial, "device": "fixture", "decoder": "fake.avc",
            "masterSha256": "e" * 64, "clipSha256": ("c" if k < 2 else "d") * 64,
            "apkSha256": "a" * 64, "configSha256": "b" * 64,
            "telemetry": {
                "runId": f"test-{trial}-{k}", "sample": 4, "playing": True,
                "mode": mode, "overlay": False, "thermal": "0", "lab": True,
                "sourceFps": 25.0, "returnUnconfirmed": False,
                "effects": 4-k if mode == "GL" else 0,
                "filterDraws": 25 if mode == "GL" else None,
                "videoSlot": "EDGE" if mode == "GL" else "DIRECT",
                "presentation_path": "FALLBACK_GL", "presented_size": "3840x2160",
                "source_size": size, "refreshHz": 50.0, "color": "SDR",
                "mime": "video/avc", "durationMs": 1000, "videoRendered": 25 - k,
                "videoDropped": k, "videoFps": 25 - k, "uiP95Ms": 20, "uiMissed": k,
            },
            "trace": {"layerId": "42", "sha256": "d" * 64, "startNs": (10*trial+k)*10**9,
                      "CLIENT": client[k], "DEVICE": 10-client[k], "SIDEBAND": 0},
            "receipt": {"schema_version": 4, "presentation_path": "FALLBACK_GL",
                        "presented_size": [3840, 2160], "apk_sha256": "a" * 64,
                        "display_mode": {"mActiveModeId": "5", "refresh": 50.0}},
        })
    return rows


class MatrixTests(unittest.TestCase):
    def test_reject_unobserved_shader_or_aborted_sample(self):
        for index, key, value in [(0, "filterDraws", 0), (0, "filterDraws", None), (1, "filterDraws", 1),
                                  (0, "stopReason", "GL_UNCONFIRMED"), (0, "videoSlot", "AUTO")]:
            rows = fixture()
            rows[index]["telemetry"][key] = value
            with self.assertRaises(ValueError):
                analyze(rows)

    def test_bound_android_export_with_receipts(self):
        rows = fixture()
        records = [{"keys": {"sharpness": "UNSUPPORTED"}}]
        for row in rows:
            t = row.pop("telemetry")
            row.update(runId=t["runId"], sample=t["sample"])
            receipt = row.pop("receipt")
            receipt.update(profile=t["mode"], drops=t["videoDropped"],
                           params={"runId": t["runId"], "sample": str(t["sample"])})
            records.extend((t, receipt))
        raw = b"\n".join(json.dumps(r).encode() for r in records)
        self.assertEqual(analyze(bind(raw, rows))["state"], "TESTED")
        with self.assertRaisesRegex(ValueError, "duplicate"):
            bind(raw + b"\n" + raw, [])

    def test_binder_rejects_mixed_receipt_or_unstable_window(self):
        t = fixture()[0]["telemetry"]
        receipt = {"schema_version": 4, "profile": "DIRECT",
                   "params": {"runId": t["runId"], "sample": "4"}}
        def manifest():
            return [{"runId": t["runId"], "sample": 4}]
        with self.assertRaisesRegex(ValueError, "mismatched"):
            bind((json.dumps(t) + "\n" + json.dumps(receipt)).encode(), manifest())
        with self.assertRaisesRegex(ValueError, "stable"):
            bind(json.dumps(dict(t, durationMs=0)).encode(), manifest())

    def test_paired_interaction(self):
        report = analyze(fixture()[::-1])
        self.assertEqual(report["state"], "TESTED")
        self.assertEqual(report["pairedDeltas"]["externalClientPct"], {
            "glAt1080": -10, "glAt2160": -30, "resolutionGl": 20,
            "resolutionDirect": 40, "interaction": -20})
        self.assertEqual(report["pairedDeltas"]["videoDropPct"]["resolutionDirect"], 8)
        self.assertEqual(report["pairedDeltas"]["videoFps"]["resolutionGl"], -2)

    def test_deltas_before_median(self):
        rows = fixture(1, (0, 8, 0, 1)) + fixture(2, (2, 2, 2, 2)) + fixture(3, (8, 9, 0, 4))
        report = analyze(rows)
        self.assertEqual(report["pairedDeltas"]["externalClientPct"]["glAt1080"], -10)

    def test_no_hwc_guess_from_receipt_or_route(self):
        rows = fixture()
        del rows[0]["trace"]
        rows[0]["receipt"]["hwc_composition_type"] = "DEVICE"
        report = analyze(rows)
        self.assertEqual(report["state"], "N_D")
        self.assertIsNone(report["pairedDeltas"]["externalClientPct"])
        self.assertEqual(report["pairedDeltas"]["uiMissedPerSec"]["resolutionGl"], 2)

    def test_missing_values_do_not_become_zero(self):
        rows = fixture()
        rows[0]["telemetry"].update(videoRendered=None, videoDropped=None, videoFps=None, uiP95Ms=None)
        report = analyze(rows)
        for metric in ("uiP95Ms", "videoDropPct", "videoFps"):
            self.assertIsNone(report["pairedDeltas"][metric])
        self.assertEqual(analyze(fixture()[:-1])["state"], "N_D")

    def test_overlay_controlled_and_distinct_encodes(self):
        rows = fixture()
        for row in rows:
            row["telemetry"]["overlay"] = True
            del row["receipt"]
        self.assertTrue(analyze(rows)["overlay"])
        for row in rows:
            row["clipSha256"] = rows[0]["clipSha256"]
        with self.assertRaisesRegex(ValueError, "identical files"):
            analyze(rows)

    def test_reject_confounds(self):
        for section, key, value in [
            (None, "masterSha256", "a"*64), (None, "clipSha256", "a"*64),
            (None, "configSha256", "f"*64),
            (None, "device", "other"), (None, "decoder", "other"), (None, "apkSha256", "b"*64),
            ("telemetry", "effects", 1), ("telemetry", "presentation_path", "TUNNEL"),
            ("telemetry", "mode", "MQF"), ("telemetry", "source_size", "854x480"),
            ("telemetry", "lab", False), ("telemetry", "returnUnconfirmed", True),
            ("telemetry", "sourceFps", 30), ("telemetry", "thermal", "1"), ("telemetry", "overlay", True),
            ("telemetry", "refreshHz", 60), ("telemetry", "presented_size", "1920x1080"),
            ("telemetry", "playing", False), ("telemetry", "color", "HDR"),
            ("telemetry", "videoFps", 33), ("telemetry", "thermal", "UNKNOWN"),
            ("telemetry", "mime", "video/hevc"), ("telemetry", "durationMs", 0),
            ("telemetry", "uiP95Ms", float("nan")), ("telemetry", "runId", "test-1-0"),
            ("receipt", "presented_size", [1920, 1080]), ("receipt", "tunnel_engaged", True),
            ("trace", "SIDEBAND", 1), ("trace", "CLIENT", -1), ("trace", "startNs", 10**10),
        ]:
            rows = fixture()
            (rows[-1][section] if section else rows[-1])[key] = value
            with self.subTest(key=key), self.assertRaises(ValueError):
                analyze(rows)


if __name__ == "__main__":
    unittest.main()
