#!/usr/bin/env python3
"""Tests for the SPEC-INAPP-4K UHD acceptance harness (T11)."""
from __future__ import annotations

import json
import subprocess
import sys
import tempfile
import unittest
from pathlib import Path

import numpy as np
from PIL import Image, ImageFilter

ROOT = Path(__file__).resolve().parent
sys.path.insert(0, str(ROOT))
import uhd_acceptance as harness  # noqa: E402


def _image(path: Path, kind: str = "sharp") -> None:
    w, h = 640, 360
    a = np.zeros((h, w, 3), dtype=np.uint8)
    a[:, : w // 2] = [20, 20, 30]
    a[:, w // 2:] = [200, 200, 210]
    a[100:260, : w // 2] = [180, 40, 40]
    a[100:260, w // 2:] = [40, 40, 180]
    if kind == "overshoot":
        a[100:260, w // 2 - 2:w // 2] = [255, 255, 255]
        a[100:260, w // 2:w // 2 + 2] = [0, 0, 0]
    image = Image.fromarray(a)
    if kind == "blur":
        image = image.filter(ImageFilter.GaussianBlur(1.5))
    image.save(path)


class HarnessTest(unittest.TestCase):
    def setUp(self) -> None:
        self.tmp = tempfile.TemporaryDirectory()
        self.dir = Path(self.tmp.name)

    def tearDown(self) -> None:
        self.tmp.cleanup()

    def receipt(self, *, capture: Path | None = None, kind: str = "player", distance: float = 2.0,
                presented=(1920, 1080), active=(0, 0, 640, 360), path: Path | None = None) -> Path:
        payload = {
            "presentation_path": "GL_CHAIN",
            "presented_size": [presented[0], presented[1]],
            "canvas": [1920, 1080],
            "canvas_limited": False,
            "active_region": list(active),
            "capture": str(capture or (self.dir / "missing.png")),
            "capture_kind": kind,
            "viewing_distance_m": distance,
        }
        p = path or (self.dir / "receipt.json")
        p.write_text(json.dumps(payload), encoding="utf-8")
        return p

    def test_thresholds_are_selected_by_presented_size(self):
        self.assertEqual(harness.required_distance_m(1080), 2.0)
        self.assertEqual(harness.required_distance_m(2160), 2.5)
        self.assertEqual(harness.required_distance_m(1440), 2.0)
        self.assertIsNone(harness.required_distance_m(720))

    def test_sharp_capture_passes_at_1080(self):
        image = self.dir / "sharp.png"
        _image(image)
        result = harness.evaluate(harness.load_receipt(self.receipt(capture=image)))
        self.assertEqual(result["status"], harness.PASS, result)
        self.assertEqual(result["required_distance_m"], 2.0)
        self.assertLessEqual(result["metrics"]["luma_overshoot_pct"], 2.0)
        self.assertLessEqual(result["metrics"]["chroma_overshoot_pct"], 2.0)
        self.assertLessEqual(result["metrics"]["contour_rms_px"], 0.5)

    def test_sharp_capture_passes_at_2160_with_2_5m(self):
        image = self.dir / "sharp2160.png"
        _image(image)
        result = harness.evaluate(harness.load_receipt(self.receipt(capture=image, distance=2.5, presented=(3840, 2160))))
        self.assertEqual(result["status"], harness.PASS, result)
        self.assertEqual(result["required_distance_m"], 2.5)

    def test_overshoot_fails(self):
        image = self.dir / "over.png"
        _image(image, "overshoot")
        result = harness.evaluate(harness.load_receipt(self.receipt(capture=image)))
        self.assertEqual(result["status"], harness.FAIL, result)
        self.assertGreater(result["metrics"]["luma_overshoot_pct"], 2.0)

    def test_blurred_contour_fails(self):
        image = self.dir / "blur.png"
        _image(image, "blur")
        result = harness.evaluate(harness.load_receipt(self.receipt(capture=image)))
        self.assertEqual(result["status"], harness.FAIL, result)
        self.assertGreater(result["metrics"]["contour_rms_px"], 0.5)

    def test_missing_capture_is_nd_not_pass(self):
        result = harness.evaluate(harness.load_receipt(self.receipt(capture=None)))
        self.assertEqual(result["status"], harness.N_D, result)
        self.assertNotEqual(result["status"], harness.PASS)

    def test_fixture_capture_kind_is_nd_not_pass(self):
        image = self.dir / "fixture.png"
        _image(image)
        result = harness.evaluate(harness.load_receipt(self.receipt(capture=image, kind="fixture")))
        self.assertEqual(result["status"], harness.N_D, result)
        self.assertIn("not a player/device measurement", " ".join(result["reasons"]))

    def test_too_close_distance_fails(self):
        image = self.dir / "sharp.png"
        _image(image)
        result = harness.evaluate(harness.load_receipt(self.receipt(capture=image, distance=1.5)))
        self.assertEqual(result["status"], harness.FAIL, result)
        self.assertIn("viewing_distance_m", " ".join(result["reasons"]))

    def test_missing_presented_size_is_invalid(self):
        image = self.dir / "sharp.png"
        _image(image)
        p = self.receipt(capture=image)
        payload = json.loads(p.read_text(encoding="utf-8"))
        del payload["presented_size"]
        p.write_text(json.dumps(payload), encoding="utf-8")
        with self.assertRaises(harness.ReceiptError):
            harness.load_receipt(p)

    def test_missing_capture_field_is_invalid(self):
        p = self.receipt()
        payload = json.loads(p.read_text(encoding="utf-8"))
        del payload["capture"]
        p.write_text(json.dumps(payload), encoding="utf-8")
        with self.assertRaises(harness.ReceiptError):
            harness.load_receipt(p)

    def test_t166_fixture_is_pattern_source_not_player_capture(self):
        fixture = ROOT.parent / "fixtures" / "spec-inapp-4k" / "evidence" / "frame-1080p_sdr.png"
        if not fixture.exists():
            self.skipTest("t166 fixture frame not present")
        result = harness.evaluate(harness.load_receipt(self.receipt(capture=fixture, kind="fixture", presented=(1920, 1080))))
        self.assertEqual(result["status"], harness.N_D, result)

    def test_declared_text_face_grid_regions_are_measured(self):
        image = self.dir / "sharp.png"
        _image(image)
        p = self.receipt(capture=image)
        payload = json.loads(p.read_text(encoding="utf-8"))
        payload["regions"] = {
            "text": [0, 0, 320, 180],
            "face": [0, 100, 320, 260],
            "grid": [0, 0, 640, 360],
        }
        p.write_text(json.dumps(payload), encoding="utf-8")
        result = harness.evaluate(harness.load_receipt(p))
        self.assertEqual(result["status"], harness.PASS, result)
        self.assertEqual(set(result["metrics"]["regions"]), {"text", "face", "grid"})

    def test_cli_pass_and_nd_exit_codes(self):
        image = self.dir / "sharp.png"
        _image(image)
        receipt = self.receipt(capture=image)
        passed = subprocess.run([sys.executable, str(ROOT / "uhd_acceptance.py"), "--receipt", str(receipt), "--json"], capture_output=True, text=True)
        self.assertEqual(passed.returncode, 0, passed.stdout + passed.stderr)
        self.assertEqual(json.loads(passed.stdout)["status"], harness.PASS)
        missing = self.receipt(capture=None, path=self.dir / "missing-receipt.json")
        nd = subprocess.run([sys.executable, str(ROOT / "uhd_acceptance.py"), "--receipt", str(missing), "--json"], capture_output=True, text=True)
        self.assertEqual(nd.returncode, 2, nd.stdout + nd.stderr)
        self.assertEqual(json.loads(nd.stdout)["status"], harness.N_D)


if __name__ == "__main__":
    unittest.main(verbosity=2)
