import json
import unittest
from pathlib import Path
from unittest.mock import patch

import reference

ROOT = Path(__file__).resolve().parents[2]


class ReferenceTest(unittest.TestCase):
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

    def synthetic(self, gap=False, reset=False):
        step = 100 if not gap else 200
        latest = 0
        def shell(cmd):
            nonlocal latest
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
            if "logcat" in cmd:
                drops = 1 if reset else 2
                return f"99.5 I UHDPROGRESS: decoderDrops=2\n110.5 I UHDPROGRESS: decoderDrops={drops}\n"
            raise AssertionError(cmd)
        with patch.object(reference.time, "sleep"):
            return reference.measure(shell, 2)["windows"]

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
