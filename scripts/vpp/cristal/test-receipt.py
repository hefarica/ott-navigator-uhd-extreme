"""Regression on a sanitized 9.5.6 baseline. No Android device or private APK needed."""
import json
from pathlib import Path
import unittest

import receipt
import traceclock


class ReceiptTests(unittest.TestCase):
    def setUp(self):
        self.report = json.loads((Path(__file__).resolve().parents[3] /
                                  "docs/vpp/cristal-f1-base.json").read_bytes())

    def test_real_baseline(self):
        r = receipt.receipt(self.report)
        windows = r["windows"]
        self.assertEqual([w["intervals"]["count"] for w in windows], [474,469,481])
        self.assertEqual([w["intervals"]["over1p5"] for w in windows], [14,20,12])
        self.assertEqual([w["drops"]["deltaMax"] for w in windows], [6,8,4])
        self.assertTrue(all(w["drops"]["fullCoverage"] for w in windows))
        self.assertTrue(all(w["display"]["applied"] is None for w in windows))
        self.assertTrue(all(w["stages"]["tGpuEndUs"] is None for w in windows))
        self.assertFalse(r["fluencyCertified"])
        for test in (receipt.f1_complete, receipt.direct_complete):
            with self.assertRaises(ValueError):
                test(r)

    def test_xiaomi_instrumentation_is_not_fluency(self):
        d = json.loads((Path(__file__).resolve().parents[3] /
                        "docs/vpp/cristal-f1-medicion.json").read_bytes())
        result = receipt.receipt(d)
        self.assertTrue(receipt.f1_complete(result))
        rows = result["windows"]
        self.assertEqual([w["intervals"]["over1p5"] for w in rows], [26, 25, 25])
        self.assertEqual([w["stages"]["targetReleaseSamples"] for w in rows], [8, 9, 8])
        self.assertEqual([w["signal"]["validSamples"] for w in rows], [3, 4, 3])
        self.assertTrue(all(w["stages"]["tReleaseNs"] is None and w["gpuNs"] is None
                            and w["composition"] == "CLIENT" for w in rows))
        self.assertFalse(result["fluencyCertified"])
        with self.assertRaises(ValueError):
            receipt.direct_complete(result)
        result["trace"]["clock"]["windows"][1]["markers"] = 0
        with self.assertRaises(ValueError):
            receipt.f1_complete(result)

    def test_truncated_trace_rejected(self):
        for block in (b"\x0a\x02X", b"\x80", b"\x0f"):
            with self.assertRaises(ValueError):
                list(traceclock.fields(block))

    def test_bad_window_or_wrong_account(self):
        self.report["sameRecent"] = False
        with self.assertRaises(ValueError):
            receipt.receipt(self.report)
        self.report["sameRecent"] = True
        self.report["windows"][1]["intervalsNs"].pop()
        with self.assertRaises(ValueError):
            receipt.receipt(self.report)

    def test_insufficient_coverage_is_not_zero_drops(self):
        self.report["windows"][1]["progressDeltas"] = []
        w = receipt.receipt(self.report)["windows"][1]
        self.assertFalse(w["drops"]["fullCoverage"])
        self.assertIsNone(w["drops"]["deltaMax"])

    def test_device_does_not_follow_from_direct(self):
        r = receipt.receipt(self.report)
        for w in r["windows"]:
            w["route"] = "NATIVE_DIRECT"
            w["drops"]["deltaMax"] = 2
        with self.assertRaises(ValueError):
            receipt.direct_complete(r)
        for w in r["windows"]:
            w["composition"] = "DEVICE"
        self.assertTrue(receipt.direct_complete(r))
        r["windows"][0]["drops"]["fullCoverage"] = False
        with self.assertRaises(ValueError):
            receipt.direct_complete(r)


if __name__ == "__main__":
    unittest.main()
