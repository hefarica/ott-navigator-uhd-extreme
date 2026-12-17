"""Offline F8 contract tests. No adb invocation, no network, no real player data."""
import contextlib
import importlib.util
import io
import json
import subprocess
import sys
import tempfile
import unittest
from pathlib import Path
from unittest.mock import patch

spec = importlib.util.spec_from_file_location("medir_f8", Path(__file__).with_name("medir_f8.py"))
f8 = importlib.util.module_from_spec(spec)
spec.loader.exec_module(f8)
PKG = "com.hfrc.ottnavigator.cristal924"
APP = "   versionCode=90524 minSdk=23 targetSdk=36\n   versionName=924AP\n"
PID = "567"
HIDDEN = "private-field"


def line(tag, row, pid=PID):
    body = json.dumps(row) if isinstance(row, dict) else row
    return f" 1700000000.031   {pid}  635 I {tag:9s}: {body}\n"


def pulse(ms, drift=10000, **overrides):
    row = dict(tipo="av_sync", build=90524, generation=81, output_generation=36, elapsed_ms=ms,
               sample_ns=ms*1000000, measured_ns=ms*1000000-1000, policy="lab4", buffer_ms=3000,
               status="aligned", decision="observed", drift_us=drift, manual_ms=0, video_clock="egl_present",
               audio_us=1000000+drift, video_us=1000000, applied=False, unused=HIDDEN)
    row.update(overrides)
    return line("av_sync", row)


def play(ms, state, kind="play_state", **overrides):
    row = dict(tipo=kind, build=90524, elapsed_ms=ms, generation=10, discontinuities=0, state=state)
    row.update(overrides)
    return line("CRISTALPLAY", row)


def gfx(start):
    return ("ignored\n---PROFILEDATA---\nFlags,IntendedVsync,FrameCompleted,\n"
            f"0,{start},{start+3000000},\n0,{start+16666700},{start+20000000},\n"
            f"1,{start+50000000},{start+60000000},\n---PROFILEDATA---\n")


class Tests(unittest.TestCase):
    def setUp(self):
        self.monitor = f8.Metrics(90524, PID)
        self.monitor.ingest(pulse(100, 999999))  # discard -T 1

    def collect(self, *rows):
        for row in rows:
            self.monitor.ingest(row)
        return self.monitor.report()

    def test_identity_and_input_validation(self):
        for pkg, (code, names) in f8.PACKAGES.items():
            for name in names:
                text = APP.replace("90524", str(code)).replace("924AP", name)
                self.assertEqual(f8.identity(pkg, text)["versionName"], name)
        for bad in ("", APP + "versionName=923AV", APP.replace("924AP", HIDDEN),
                    APP.replace("90524", "90523")):
            self.assertIsNone(f8.identity(PKG, bad))
        for serial in ("", "-a", "x y", "x;y", "test\n"):
            with self.assertRaises(ValueError):
                f8.Device(serial, PKG)
        with self.assertRaises(ValueError):
            f8.Device("demo", PKG + ";")

    def test_present_timestamps(self):
        def events(ms,n,slow,source="egl_present",generation=1):
            return pulse(ms,present_clock=source,generation=generation,present_intervals=n,
                present_gt30=slow,present_gt60=0,present_duration_ns=n*20000000,
                present_rejected=5+n//100)
        r = self.collect(events(100,200,40),events(225,300,60),events(350,300,60),
            events(475,0,0,generation=2),events(600,100,0,generation=2),
            events(725,0,0,"codec_surface",3),events(850,200,10,"codec_surface",3),
            events(975,400,20,"egl_latch",4),events(1100,500,21,"egl_latch",4))
        metrics=r["presentation_by_clock"]
        self.assertEqual(set(metrics),{"egl_present","codec_surface"})
        self.assertEqual(metrics["egl_present"]["intervals"],200)
        self.assertEqual(metrics["egl_present"]["gt_30ms_pct"],10.0)
        self.assertEqual(metrics["egl_present"]["fps"],50.0)
        self.assertEqual(metrics["egl_present"]["sampled_seconds"],4.0)
        self.assertEqual(metrics["codec_surface"]["gt_30ms_pct"],5.0)
        self.assertEqual(metrics["egl_present"]["rejected"],2)

    def test_present_unavailable(self):
        r=self.collect(pulse(100),pulse(225,present_clock="egl_latch"),
                       pulse(350,present_clock="egl_present",present_intervals=-1),
                       pulse(475,present_clock=["untrusted"]))
        self.assertIsNone(r["presentation_by_clock"])

    def test_missing_is_not_zero(self):
        report = self.collect(line("Cristal", HIDDEN), pulse(100, build=90523),
                              pulse(225, measured_ns=None), line("av_sync", "{}"))
        self.assertEqual(report["pulses"], 1)
        for field in ("abs_drift_ms", "observed_rebuffers", "dropped_frames_delta",
                      "pulse_outside_100_200_ms", "epg_last", "clap_external_ms"):
            self.assertIsNone(report[field])
        self.assertNotIn(HIDDEN, json.dumps(report))

    def test_pair_checks_and_gaps(self):
        report = self.collect(
            pulse(500, -1000), pulse(625, 8000, applied=True), pulse(750, -14000, manual_ms=17),
            pulse(875, -100000, status="excluded"), pulse(1000, decision="discontinuous_clocks"),
            pulse(1125, measured_ns=1), pulse(1250, drift_us=11000),
            pulse(1500, status="no_paired_output_clocks"), pulse(1650, measured_ns=None),
            pulse(1775, status="policy_unavailable", policy="unavailable", video_clock=HIDDEN),
            pulse(1775), pulse(2320, generation=82, audio_us=None), pulse(2445, generation=82, status="sample_error"))
        self.assertEqual(report["paired"], 4)
        self.assertEqual(report["abs_drift_ms"]["p99"], 14)
        self.assertEqual(report["lab4_zero_manual_abs_drift_ms"]["p95"], 8)
        self.assertEqual(report["offset_heard_samples"], 1)
        self.assertEqual(report["pulse_outside_100_200_ms"], 1)
        self.assertEqual(report["policy_unavailable"], 1)
        self.assertEqual(report["no_paired_output_clocks"], 1)
        self.assertEqual(report["sample_errors"], 1)
        self.assertNotIn(HIDDEN, json.dumps(report))

    def test_quantiles_not_rounded(self):
        self.assertEqual(f8.summary(range(1, 101))["p95"], 95)
        self.assertEqual(f8.summary(range(1, 101))["p99"], 99)
        self.assertEqual(self.collect(pulse(500, drift=14999))["abs_drift_ms"]["p95"], 14.999)

    def test_drop_frame_and_rebuffer_events(self):
        report = self.collect(
            play(1, "BUFFERING"), play(10, "PLAYING"),
            play(11, "PLAYING", "play_stats", dropped_frames=100, video_frames=1000),
            play(1011, "PLAYING", "play_stats", dropped_frames=102, video_frames=1050, fps=50, hz=60),
            play(1012, "PAUSED"), play(1052, "BUFFERING"), play(1500, "PLAYING"),
            play(1600, "BUFFERING"), play(1650, "BUFFERING"), play(1660, "READY"), play(1800, "PLAYING"),
            play(1900, "BUFFERING", discontinuities=1), play(1950, "PLAYING", discontinuities=1),
            play(2000, "BUFFERING", generation=11), play(2010, "PLAYING", generation=11))
        self.assertEqual(report["observed_rebuffers"], 1)
        self.assertEqual(report["recovered_rebuffer_ms"]["max"], 200)
        self.assertEqual(report["media3_rendered_fps"], 50)
        self.assertEqual(report["dropped_frames_delta"], 2)
        self.assertEqual(report["panel_hz"]["min"], 60)

    def test_epg_ui_and_privacy(self):
        report = self.collect(line("CRISTALEPG", "query_ms=3000", pid="678"),
            line("CRISTALEPG", "visible_rows=6 query_ms=120"),
            line("CRISTALNAV", f"size=28000 results=321 filterUiMs=108 url={HIDDEN}"),
            line("CRISTALEPG", "mapped=23 unmapped=2 covered=22 fetch_ms=20000 downloaded=1 stale=0 error=0"),
            line("CRISTALEPG", "mapped=23 unmapped=2 covered=21 fetch_ms=1 downloaded=0 stale=1 error=1"),
            line("av_sync", "{"+HIDDEN), line("CRISTALNAV", "query_ms=9"))
        self.assertEqual(report["fresh_epg_fetch_ms"]["samples"], 1)
        self.assertEqual(report["fresh_epg_fetch_ms"]["min"], 20000)
        self.assertEqual(report["epg_last"]["coverage_pct"], 84)
        self.assertEqual(report["guide_query_ms"]["max"], 120)
        self.assertEqual(report["filter_ui_ms"]["max"], 108)
        self.assertNotIn(HIDDEN, json.dumps(report))

    def test_render_and_ui_rings(self):
        ring = f8.Intervals()
        ring.add(f8.surface_times("16666667\n0 20000000 0\n0 40000000 0\n"))
        ring.add(f8.surface_times("0 20000000 0\n0 40000000 0\n0 60000000 0\n0 90000000 0\n0 150000000 0\n"))
        ring.add(f8.surface_times("0 90000000 0\n0 150000000 0\n0 9223372036854775807 0\n"))
        data = ring.report()
        self.assertEqual(data["gt_30ms_pct"], 100/3)
        self.assertEqual(data["ge_60ms"], 1)
        self.assertEqual(data["interval_ms"]["samples"], 3)
        self.assertAlmostEqual(data["sampled_seconds"], .11)
        ring.add({})
        ring.add({900000000: None, 920000000: None})
        self.assertEqual(ring.report()["interval_ms"]["samples"], 3)
        self.assertEqual(f8.ui_times(gfx(10)+gfx(20)), {})
        self.assertEqual(f8.ui_times(gfx(1000))[1000], 3000000)
        ui = f8.Intervals()
        ui.add(f8.ui_times(gfx(1000)))
        ui.add(f8.ui_times(gfx(16667700)))
        self.assertAlmostEqual(ui.report()["sampled_fps"], 60, places=3)

    def test_system_limits(self):
        sysinfo = f8.System()
        sysinfo.add("Permission denied", "")
        self.assertIsNone(sysinfo.report()["rss_bytes"])
        self.assertIsNone(sysinfo.report()["thermal_zone_C"])
        sysinfo.add("VmRSS:\t65721 kB\n", "thermal_zone1 43250\nthermal_zone2 54\n")
        self.assertEqual(sysinfo.report()["rss_bytes"]["max"], 65721 * 1024)
        self.assertEqual(sysinfo.report()["thermal_zone_C"]["1"]["max"], 43.25)
        self.assertEqual(sysinfo.report()["thermal_uninterpreted"], 1)

    def test_complete_run_with_only_synthetic_adb(self):
        commands = []
        fake_clock = [0.0]
        log = line("Cristal", HIDDEN) + pulse(100) + pulse(225)
        class Proc:
            stdout = io.BytesIO(log.encode("utf-8"))
            def poll(self): return None
            def terminate(self): pass
            def wait(self, timeout): pass
        def fake_log(cmd, **kw):
            self.assertIn("--pid="+PID, cmd)
            self.assertIn("*:S", cmd)
            self.assertNotIn("-c", cmd)
            self.assertNotIn("shell", kw)
            return Proc()
        def fake_run(cmd, **kwargs):
            self.assertEqual(cmd[:4], ["adb", "-s", HIDDEN, "shell"])
            commands.append(cmd[-1])
            v = APP if "package " in cmd[-1] else PID if "pidof " in cmd[-1] else ""
            return subprocess.CompletedProcess([], 0, v.encode("ascii"))
        def wait(t): fake_clock[0] += t
        with tempfile.TemporaryDirectory() as folder:
            f = Path(folder) / "fixture.json"
            args = ["medir_f8.py", "--device", HIDDEN, "--package", PKG,
                    "--case", "C1", "--minutes", "1", "--out", str(f)]
            with patch.object(f8.time, "sleep", wait), patch.object(f8.time, "monotonic", lambda: fake_clock[0]), \
                 patch.object(subprocess, "run", fake_run), patch.object(subprocess, "Popen", fake_log), \
                 patch.object(sys,"argv",args), contextlib.redirect_stdout(io.StringIO()), \
                 contextlib.redirect_stderr(io.StringIO()):
                self.assertIn(f8.main(), (0,1))  # isolated stream may finish before capture ends
                self.assertEqual(f8.main(), 2)  # refuse overwrite
            text = f.read_text()
            self.assertNotIn(HIDDEN, text)
            self.assertEqual(json.loads(text)["versionName"], "924AP")
            self.assertEqual(json.loads(text)["elapsed_seconds"], 60)
            self.assertEqual(json.loads(text)["player"]["paired"], 2)
        for cmd in commands:
            self.assertTrue(cmd.startswith(("dumpsys package ", "pidof ", "cat /proc/", "ps -p ",
                "for t in /sys/class/thermal/", "dumpsys gfxinfo ", "layers=$(dumpsys SurfaceFlinger")))
            for denied in ("install", "input ", "force-stop", "reset", "clear", "logcat -c", "reboot"):
                self.assertNotIn(denied, cmd)


    def test_swap_approx_clock_is_measured_and_labelled_approximate(self):
        def events(ms, n, slow, generation=1):
            return pulse(ms, present_clock="swap_approx", generation=generation,
                present_intervals=n, present_gt30=slow, present_gt60=0,
                present_duration_ns=n*20000000, present_rejected=0,
                video_clock="swap_approx", clock_uncertainty_ms=34)
        r = self.collect(events(100, 10, 1), events(300, 20, 2))
        m = r["presentation_by_clock"]["swap_approx"]
        self.assertTrue(m["approximate"])
        self.assertEqual(m["uncertainty_ms"], 34)
        self.assertEqual(m["intervals"], 10)
        self.assertEqual(m["fps"], 50.0)
        self.assertEqual(r["video_clock_samples"]["swap_approx"], 2)

    def test_gl_events_are_counted_without_free_text(self):
        r = self.collect(
            line("UHDGLES", "status=HOLD_NATIVE chain=- effects=0 passthrough= canvas=0x0 active=0x0 "
                 "pillarbox=0 reason=presented cadence 2.1 fps < 45% of 25 fps (level=MOBILE); native path, hardware scaler"),
            line("UHDGLES", "live level=FIT cause=over_wall"),
            line("UHDTS", "native fallback for 1080p sports after drops=13"),
            line("UHDPROGRESS", "positionMs=4200 frames=90 decoderDrops=13 source=x"))
        g = r["gl_events"]
        self.assertEqual(g["hold_native"], 1)
        self.assertEqual(g["hold_presented_cadence"], 1)
        self.assertEqual(g["live_level_changes"], 1)
        self.assertEqual(g["native_fallback"], 1)
        self.assertEqual(r["last_progress"], (4200, 90, 13))
        self.assertNotIn("presented cadence", json.dumps(r))

    def test_swap_gap_and_presented_fps_series(self):
        r = self.collect(pulse(100, presented_fps=48.0, swap_gap_p50_ms=12.0, swap_gap_p95_ms=20.0),
                         pulse(200, presented_fps=50.0, swap_gap_p50_ms=14.0, swap_gap_p95_ms=24.0))
        self.assertEqual(r["presented_fps"]["samples"], 2)
        self.assertEqual(r["swap_gap_p95_ms"]["max"], 24.0)

if __name__ == "__main__":
    unittest.main(verbosity=2)
