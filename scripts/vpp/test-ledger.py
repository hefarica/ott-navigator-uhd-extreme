"""Synthetic contract tests only. These fixtures are not measurements of a device."""
import math
import tempfile
import unittest
from pathlib import Path

from ledger import bars, digest, evaluate, journal


def fixture(fps=50):
    def run(index, candidate):
        run_id = f"synthetic-{index}-{candidate}"
        row = dict(
            session="synthetic", device="fixture", firmware="v0", panel="reference",
            decoder="fake", captureDevice="fake", captureKind="HDMI_CAPTURE",
            apkSha256=digest("apk"), clipSha256=digest("clip"), protocolSha256=digest("method"),
            fps=fps, clockErrorNs=100000, traceSha256=digest("trace" + run_id),
            captureSha256=digest("capture" + run_id), authorized=True, hwc="DEVICE",
            rendererDrops=0, freezes=0, audioOk=True, startPtsUs=0,
            capturePtsUs=round(100 * 1e6 / fps), maskSha256=digest(index), lumaStd8=30,
            frames=[[round(i * 1e6 / fps), round(i * 1e9 / fps)] for i in range(math.ceil(10 * fps))],
            telemetry=dict(runId=run_id, videoSlot="DIRECT", mode="MQF" if candidate else "DIRECT", effects=0,
                           playing=True, lab=True, profileIdSha256=digest("id") if candidate else None,
                           mime="video/hevc", source_size="1920x1080", color="SDR",
                           presented_size="3840x2160", presentation_path="FALLBACK_GL",
                           frameworkActive=candidate, codecState="CONFIGURED" if candidate else "NONE",
                           thermal="0", overlay=False, refreshHz=fps, sourceFps=fps,
                           returnUnconfirmed=False, stopReason=None, mqf="AVAILABLE"),
        )
        if candidate:
            row.update(profile="fixture", profileVersion="v1", effectiveParamsSha256=digest("knobs"),
                       effectVerified=True, restoreVerified=True, noiseErrorPct=1, temporalMad=0.008,
                       laplacianEnergy=98, halos=False, ghosting=False, blackCrush=False, ballRegression=False)
        else:
            row.update(quietPixels=6000, detailPixels=7000, quietMaxVariance=1, p35=2, p85=5,
                       detailMinVariance=6, temporalMad=0.01, laplacianEnergy=100)
        return row

    return {"pairs": [{"native": run(i, False), "candidate": run(i, True)} for i in range(2)]}


class LedgerTest(unittest.TestCase):
    def test_sports_rates(self):
        for fps in (50, 59.94, 60000 / 1001, 60):
            result = evaluate(fixture(fps))
            self.assertEqual("ELIGIBLE", result["state"], result)
            self.assertAlmostEqual(10, result["pairs"][0]["quality"]["efficiency"])

    def test_unknown_and_tamper(self):
        for key, value in (("authorized", False), ("restoreVerified", False), ("hwc", "UNKNOWN"),
                           ("captureKind", "SCREENSHOT"), ("lumaStd8", 0), ("temporalMad", float("nan")),
                           ("audioOk", None), ("firmware", "other"), ("profileVersion", "changed"),
                           ("maskSha256", digest("different")), ("capturePtsUs", 0),
                           ("effectVerified", False), ("session", "other"), ("fps", 48)):
            data = fixture()
            data["pairs"][1]["candidate"][key] = value
            self.assertEqual("N_D", evaluate(data)["state"], key)

    def test_one_pair_duplicate_or_missing_evidence(self):
        data = fixture()
        data["pairs"].pop()
        self.assertEqual("N_D", evaluate(data)["state"])
        data["pairs"] *= 2
        self.assertEqual("N_D", evaluate(data)["state"])
        data = fixture()
        del data["pairs"][0]["native"]["traceSha256"]
        self.assertEqual("N_D", evaluate(data)["state"])

    def test_mqf_requires_active_and_configured(self):
        for key, value in (("lab", False), ("profileIdSha256", digest("other")), ("frameworkActive", None), ("frameworkActive", False),
                           ("codecState", "FAILED"), ("videoSlot", "EDGE"), ("effects", 1), ("color", "DV"),
                           ("returnUnconfirmed", True), ("stopReason", "DECODER_DROPS"),
                           ("thermal", "3"), ("sourceFps", 24), ("mqf", "NO_SERVICE")):
            data = fixture()
            data["pairs"][0]["candidate"]["telemetry"][key] = value
            self.assertEqual("N_D", evaluate(data)["state"], key)
        data = fixture()
        for pair in data["pairs"]:
            pair["candidate"]["telemetry"].update(mode="GL", frameworkActive=None, codecState="NONE",
                                                  effects=3, filterDraws=50, videoSlot="EDGE")
        self.assertEqual("ELIGIBLE", evaluate(data)["state"])
        for draws in [None, 0, -1, True]:
            data["pairs"][0]["candidate"]["telemetry"]["filterDraws"] = draws
            self.assertEqual("N_D", evaluate(data)["state"])

    def test_quality_limits(self):
        for key, value in (("hwc", "CLIENT"), ("rendererDrops", 1), ("freezes", 1),
                           ("halos", True), ("ghosting", True), ("blackCrush", True),
                           ("ballRegression", True), ("laplacianEnergy", 96),
                           ("temporalMad", 0.01), ("temporalMad", 0.0093), ("noiseErrorPct", 20)):
            data = fixture()
            data["pairs"][0]["candidate"][key] = value
            self.assertEqual("REJECTED", evaluate(data)["state"], key)

    def test_no_infinite_efficiency(self):
        data = fixture()
        for energy in (99.99, 100, 102):
            data["pairs"][0]["candidate"]["laplacianEnergy"] = energy
            metrics = evaluate(data)["pairs"][0]["quality"]
            self.assertIsNone(metrics["efficiency"])
            self.assertTrue(metrics["detailRetained"])

    def test_drop_duplicate_or_stall(self):
        data = fixture()
        frames = data["pairs"][0]["candidate"]["frames"]
        frames[5][0] = frames[4][0]  # repeated PTS is a loss against the native
        self.assertEqual("REJECTED", evaluate(data)["state"])
        for i in (6, 7):
            frames[i][0] = frames[4][0]
        self.assertEqual("missing PTS", evaluate(data)["reason"])
        data = fixture()
        for frame in data["pairs"][1]["candidate"]["frames"][50:]:
            frame[1] += 100000000
        self.assertEqual("REJECTED", evaluate(data)["state"])

    def test_roi_and_clock(self):
        for key, value in (("quietPixels", 4999), ("detailPixels", 123), ("temporalMad", 0.05),
                           ("quietMaxVariance", 2), ("detailMinVariance", 5), ("clockErrorNs", 1e9)):
            data = fixture()
            data["pairs"][0]["native"][key] = value
            self.assertEqual("N_D", evaluate(data)["state"], key)

    def test_missing_evidence_can_be_queried_but_never_promoted(self):
        with tempfile.TemporaryDirectory() as tmp:
            path = Path(tmp) / "local.jsonl"
            result = evaluate({})
            entry = journal(path, result)
            self.assertEqual("N_D", entry["state"])
            self.assertEqual(entry, journal(path, result, lookup=True))

    def test_journal_invalidation(self):
        with tempfile.TemporaryDirectory() as tmp:
            path = Path(tmp) / "local.jsonl"
            data = fixture()
            data["private"] = "must-never-appear"
            first = evaluate(data)
            journal(path, first)
            self.assertNotIn("must-never-appear", path.read_text())
            self.assertEqual("ELIGIBLE", journal(path, first, lookup=True)["state"])
            for pair in data["pairs"]:
                for row in pair.values():
                    row["firmware"] = "updated"
            changed = evaluate(data)
            with self.assertRaises(ValueError):
                journal(path, changed, lookup=True)
            journal(path, changed)
            path.write_text(path.read_text().replace("ELIGIBLE", "REJECTED", 1))
            with self.assertRaises(ValueError):
                journal(path, changed)

    def test_bar_luminance_and_d65(self):
        levels = bars(0.05, 100)["Y"]
        self.assertEqual(0.05, levels["16"])
        self.assertEqual(100, levels["235"])
        observed = {"patches": {k: dict(x=.3127, y=.329, Y=v) for k, v in levels.items()},
                    "maxCdError": .02, "maxXyError": .001}
        self.assertTrue(bars(.05, 100, observed)["withinTolerance"])
        observed["patches"]["17"]["Y"] = .05
        observed["patches"]["235"]["x"] = .35
        result = bars(.05, 100, observed)
        self.assertFalse(result["withinTolerance"])
        self.assertFalse(result["checks"]["17"])
        self.assertFalse(result["checks"]["235"])
        with self.assertRaises(ValueError):
            bars(100, 100)


if __name__ == "__main__":
    unittest.main()
