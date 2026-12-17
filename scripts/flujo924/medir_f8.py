#!/usr/bin/env python3
"""F8. Mediciones ADB de solo lectura, con una aplicación y un dispositivo explícitos."""
import argparse
import collections
import datetime
import json
import math
import re
import subprocess
import sys
import threading
import time
from pathlib import Path

PACKAGES = {
    "com.hfrc.ottnavigator.cristal921": (90521, ("921AP",)),
    "com.hfrc.ottnavigator.cristal923": (90523, ("923AP", "923AV")),
    "com.hfrc.ottnavigator.cristal924": (90524, ("924AP",)),
}
CASES = ("C1", "C2", "C3", "UI", "CLAP")
LOG = re.compile(r"^\s*\d{9,12}\.\d+\s+(\d+)\s+\d+\s+[IDWE]\s+([A-Za-z_]+)\s*:\s*(.*)$")
TERM = re.compile(r"(?:^|\s)([a-zA-Z_]{1,24})=(\d{1,15})(?=\s|$)")
THERMAL = ('for t in /sys/class/thermal/thermal_zone[0-9]*; do '
           '[ -r "$t/temp" ] && echo "${t##*/} $(cat "$t/temp" 2>/dev/null)"; done; true')
EPG_KEYS = ("bytes", "channels", "programmes", "bad_times", "mapped", "unmapped",
            "covered", "fetch_ms", "downloaded", "stale", "error")


def number(obj, key, lo=0, hi=2**63-1):
    v = obj.get(key)
    return v if type(v) is int and lo <= v <= hi else None


def summary(series):
    """Nearest rank. No samples means no estimate."""
    if not series:
        return None
    v = sorted(series)
    return {"samples": len(v), "min": v[0], "max": v[-1],
            **{"p"+str(p): v[(p*len(v)-1)//100] for p in (50, 95, 99)}}


def identity(package, text):
    if package not in PACKAGES:
        return None
    code, names = PACKAGES[package]
    names_seen = set(re.findall(r"(?m)^\s*versionName=(\S+)", text))
    codes_seen = set(re.findall(r"(?m)^\s*versionCode=(\d+)\b", text))
    if codes_seen != {str(code)} or len(names_seen) != 1 or not names_seen.issubset(names):
        return None
    return {"package": package, "versionCode": code, "versionName": names_seen.pop()}


class Metrics:
    """No retained log lines. Free text never becomes a metric label."""
    def __init__(self, code, pid):
        self.code, self.pid = code, pid
        self.events = collections.Counter()
        self.sources = collections.Counter()
        self.last = self.pair = self.epg = None
        self.drift, self.auto, self.gaps, self.buffer = [], [], [], []
        self.filters, self.queries, self.rows = [], [], []
        self.presentation_prev = None
        self.presentation_totals = collections.defaultdict(collections.Counter)
        self.prev_stats = self.boundary = self.rebuffer_ms = None
        self.playing = False
        self.presented_fps, self.swap_p50, self.swap_p95 = [], [], []
        self.recovered, self.rates, self.panel, self.refresh = [], [], [], []
        self.first = True

    def ingest(self, line):
        match = LOG.fullmatch(line.rstrip("\r\n"))
        if not match or match[1] != self.pid:
            return
        if self.first:
            # -T 1 can replay one row from the previous run.
            self.first = False
            return
        tag, body = match[2], match[3]
        if tag in ("av_sync", "CRISTALPLAY"):
            try:
                row = json.loads(body)
            except (ValueError, RecursionError):
                self.events["malformed"] += 1
                return
            if type(row) is dict and row.get("build") == self.code:
                if tag == "av_sync" and row.get("tipo") == "av_sync":
                    self.sync(row)
                elif tag == "CRISTALPLAY":
                    self.play(row)
            return
        if tag in ("UHDGLES", "UHDTS", "UHDPROGRESS", "UHDOUTPUT"):
            self.gl(tag, body)
            return
        fields = {key: int(value) for key, value in TERM.findall(body)}
        if tag == "CRISTALNAV" and "filterUiMs" in fields:
            self.filters.append(fields["filterUiMs"])
        if tag == "CRISTALEPG":
            if "query_ms" in fields:
                self.queries.append(fields["query_ms"])
                if "visible_rows" in fields:
                    self.rows.append(fields["visible_rows"])
            if "mapped" in fields and "unmapped" in fields:
                self.epg = {k: fields.get(k) for k in EPG_KEYS}
                if (fields.get("downloaded") == 1 and fields.get("error") == 0
                        and fields.get("stale") == 0 and "fetch_ms" in fields):
                    self.refresh.append(fields["fetch_ms"])
                total = fields["mapped"] + fields["unmapped"]
                covered = self.epg["covered"]
                self.epg["coverage_pct"] = (100.0 * covered / total
                    if covered is not None and covered <= fields["mapped"] and total else None)

    def play(self, row):
        kind, state = row.get("tipo"), row.get("state")
        generation, at = number(row, "generation"), number(row, "elapsed_ms")
        discontinuity = number(row, "discontinuities")
        if (kind not in ("play_state", "play_stats") or None in (generation, at, discontinuity)
                or state not in ("PLAYING", "BUFFERING", "PAUSED", "READY", "IDLE", "ENDED")):
            return
        key = generation, discontinuity
        if key != self.boundary or state in ("PAUSED", "IDLE", "ENDED"):
            self.playing, self.rebuffer_ms, self.prev_stats = False, None, None
        self.boundary = key
        e = self.events
        e["play_rows"] += 1
        if state == "PLAYING":
            e["playing_observed"] += 1
            self.playing = True
            if self.rebuffer_ms is not None and at >= self.rebuffer_ms:
                self.recovered.append(at - self.rebuffer_ms)
                self.rebuffer_ms = None
        elif kind == "play_state" and state == "BUFFERING" and self.playing:
            self.playing = False
            self.rebuffer_ms = at
            e["observed_rebuffers"] += 1
        if kind != "play_stats":
            return
        for field, series in (("fps", self.rates), ("hz", self.panel)):
            value = row.get(field)
            if type(value) in (int, float) and 0 < value <= 1000:
                series.append(value)
        dropped, frames = number(row, "dropped_frames"), number(row, "video_frames")
        if self.prev_stats and 0 < at - self.prev_stats[0] < 10000:
            when, prev_drops, prev_frames, prev_state = self.prev_stats
            if None not in (dropped, prev_drops) and dropped >= prev_drops:
                e["drop_deltas"] += 1
                e["dropped_frames"] += dropped-prev_drops
            if (state == prev_state == "PLAYING" and None not in (frames, prev_frames)
                    and frames >= prev_frames):
                e["elapsed_frames_ms"] += at-when
                e["rendered_frames"] += frames-prev_frames
        self.prev_stats = at, dropped, frames, state

    def presentation(self, row, generation):
        # Counter deltas only. The first row may predate the observation.
        source = row.get("present_clock")
        if source not in ("codec_surface", "egl_present", "swap_approx"):
            self.presentation_prev = None
            return
        keys = ("intervals","gt30","gt60","duration_ns","rejected")
        values = tuple(number(row,"present_"+k) for k in keys)
        if None in values or not values[2] <= values[1] <= values[0]:
            self.presentation_prev = None
            return
        current = (generation,source)
        previous = self.presentation_prev
        self.presentation_prev = current,values
        if previous is None or previous[0] != current:
            return
        delta = tuple(b-a for a,b in zip(previous[1], values))
        n,slow,slower,dt,rejected = delta
        if (min(delta)<0 or not slower<=slow<=n or (n>0)!=(dt>0)
                or (n and dt < n+30000000*(slow+slower))):
            return
        self.presentation_totals[source].update(dict(zip(keys,delta)))

    def presentation_report(self):
        result = {}
        for source, data in self.presentation_totals.items():
            n, ns = data["intervals"],data["duration_ns"]
            if n>0 and ns>0:
                result[source] = dict(intervals=n, gt_30ms=data["gt30"], gt_60ms=data["gt60"],
                    gt_30ms_pct=100.0*data["gt30"]/n, gt_60ms_pct=100.0*data["gt60"]/n,
                    sampled_seconds=ns/1e9, fps=1e9*n/ns, rejected=data["rejected"],
                    approximate=(source == "swap_approx"),
                    uncertainty_ms=(34 if source == "swap_approx" else None))
        return result or None

    def gl(self, tag, body):
        # Counters only: reasons are classified, never stored as text.
        e = self.events
        if tag == "UHDGLES":
            if "status=HOLD_NATIVE" in body:
                e["hold_native"] += 1
                if "presented cadence" in body:
                    e["hold_presented_cadence"] += 1
                if "thermal" in body:
                    e["hold_thermal"] += 1
            elif "live level=" in body:
                e["live_level_changes"] += 1
            if "sink failure" in body:
                e["gl_sink_failures"] += 1
        elif tag == "UHDTS":
            if "native fallback" in body:
                e["native_fallback"] += 1
        elif tag == "UHDPROGRESS":
            m = re.search(r"positionMs=(\d+) frames=(\d+) decoderDrops=(\d+)", body)
            if m:
                self.last_progress = tuple(int(x) for x in m.groups())
        elif tag == "UHDOUTPUT":
            if "NATIVE_DIRECT" in body:
                e["output_native_direct"] += 1
            elif "ADAPTIVE_GL" in body:
                e["output_adaptive_gl"] += 1

    def sync(self, row):
        ev = self.events
        ev["pulses"] += 1
        status, decision = row.get("status"), row.get("decision")
        if "policy_unavailable" in (status, decision):
            ev["policy_unavailable"] += 1
        if status == "no_paired_output_clocks":
            ev["no_paired_output_clocks"] += 1
        if status == "sample_error":
            ev["sample_error"] += 1
        generation, sample = number(row, "generation"), number(row, "sample_ns", 1)
        if generation is None or sample is None:
            return
        if self.last and self.last[0] == generation:
            gap = sample - self.last[1]
            if gap <= 0:
                ev["repeated_or_older"] += 1
                return
            self.gaps.append(gap / 1e6)
            ev["outside_100_200_ms"] += int(not 100000000 <= gap <= 200000000)
        self.last = generation, sample
        self.presentation(row, generation)
        for field, series in (("presented_fps", self.presented_fps),
                              ("swap_gap_p50_ms", self.swap_p50), ("swap_gap_p95_ms", self.swap_p95)):
            value = row.get(field)
            if type(value) in (int, float) and 0 < value <= 1000:
                series.append(value)
        reserve = number(row, "buffer_ms")
        if reserve is not None:
            self.buffer.append(reserve)
        output = number(row, "output_generation")
        measured = number(row, "measured_ns", 1, sample)
        drift = number(row, "drift_us", -12000000, 12000000)
        a, v = number(row, "audio_us"), number(row, "video_us")
        if (None in (output, measured, drift, a, v) or sample - measured > 250000000
                or drift != a - v or status in ("excluded", "playback_rate", "sample_error",
                "stale_generation", "no_paired_output_clocks", "unknown_buffer")
                or decision in ("discontinuous_clocks", "incomparable_clocks", "unknown_buffer",
                "outside_pcm_range", "excluded", "no_paired_output_clocks")):
            return
        if self.pair and self.pair[:2] == (generation, output) and self.pair[2] >= measured:
            ev["repeated_or_older"] += 1
            return
        self.pair = generation, output, measured
        source = row.get("video_clock")
        self.sources[source if source in ("egl_latch", "egl_present", "codec_surface", "swap_approx") else "unknown"] += 1
        self.drift.append(abs(drift) / 1000)
        if row.get("policy") == "lab4" and number(row, "manual_ms") == 0:
            self.auto.append(abs(drift) / 1000)
            ev["offset_heard_samples"] += int(row.get("applied") is True)

    def report(self):
        e = self.events
        return dict(
            presentation_by_clock=self.presentation_report(),
            pulses=e["pulses"], malformed=e["malformed"],
            paired=len(self.drift), video_clock_samples=dict(self.sources),
            abs_drift_ms=summary(self.drift), lab4_zero_manual_abs_drift_ms=summary(self.auto),
            pulse_intervals_ms=summary(self.gaps),
            pulse_outside_100_200_ms=e["outside_100_200_ms"] if self.gaps else None,
            policy_unavailable=e["policy_unavailable"] if e["pulses"] else None,
            no_paired_output_clocks=e["no_paired_output_clocks"] if e["pulses"] else None,
            sample_errors=e["sample_error"] if e["pulses"] else None,
            repeated_or_older=e["repeated_or_older"] if e["pulses"] else None,
            offset_heard_samples=e["offset_heard_samples"] if self.auto else None,
            presented_fps=summary(self.presented_fps),
            swap_gap_p50_ms=summary(self.swap_p50), swap_gap_p95_ms=summary(self.swap_p95),
            gl_events=dict((k, e[k]) for k in ("hold_native", "hold_presented_cadence", "hold_thermal",
                "live_level_changes", "gl_sink_failures", "native_fallback",
                "output_native_direct", "output_adaptive_gl") if e[k]),
            last_progress=getattr(self, "last_progress", None),
            buffer_ms=summary(self.buffer),
            play_samples=e["play_rows"],
            source_fps=summary(self.rates), panel_hz=summary(self.panel),
            media3_rendered_fps=(1000.0 * e["rendered_frames"] / e["elapsed_frames_ms"]
                if e["elapsed_frames_ms"] else None),
            observed_rebuffers=e["observed_rebuffers"] if e["playing_observed"] >= 2 or e["observed_rebuffers"] else None,
            recovered_rebuffer_ms=summary(self.recovered),
            fresh_epg_fetch_ms=summary(self.refresh),
            dropped_frames_delta=e["dropped_frames"] if e["drop_deltas"] else None,
            epg_last=self.epg, guide_query_ms=summary(self.queries), visible_rows=summary(self.rows),
            filter_ui_ms=summary(self.filters), clap_external_ms=None)


def ui_times(text):
    """Return IntendedVsync and frame cost of the sole valid gfxinfo window."""
    windows = []
    for data in text.split("---PROFILEDATA---")[1::2]:
        rows = data.strip().splitlines()
        if not rows:
            continue
        columns = [s.strip() for s in rows[0].split(",")]
        if not all(field in columns for field in ("Flags", "IntendedVsync", "FrameCompleted")):
            continue
        indices = [columns.index(k) for k in ("Flags", "IntendedVsync", "FrameCompleted")]
        values = {}
        for line in rows[1:]:
            try:
                cells = line.split(",")
                flags, start, stop = (int(cells[k]) for k in indices)
            except (ValueError, IndexError):
                continue
            if flags == 0 and 0 < start <= stop < 2**63-1:
                values[start] = stop-start
        if values:
            windows.append(values)
    return windows[0] if len(windows) == 1 else {}


def surface_times(text):
    """The second timestamp in a latency row is the actual presentation time."""
    times = {}
    for line in text.splitlines():
        parts = line.split()
        if len(parts) == 3 and all(k.isdecimal() for k in parts):
            value = int(parts[1])
            if 0 < value < 2**63-1:
                times[value] = None
    return times


class Intervals:
    def __init__(self):
        self.last = None
        self.ms, self.draw = [], []
        self.reads = self.empty = self.disconnected = 0

    def add(self, frames):
        # Keep only pairs present together in one snapshot. Never bridge a gap.
        self.reads += 1
        if not frames:
            self.empty += 1
            self.last = None
            return
        keys = sorted(frames)
        if self.last is not None:
            if self.last not in frames:
                self.disconnected += 1
            for a, b in zip(keys, keys[1:]):
                if a >= self.last:
                    self.ms.append((b-a)/1e6)
                    if frames[b] is not None:
                        self.draw.append(frames[b]/1e6)
        self.last = keys[-1]

    def report(self):
        s = self.ms
        length = math.fsum(s) / 1000
        return dict(reads=self.reads, empty_or_ambiguous=self.empty, ring_discontinuities=self.disconnected,
                    sampled_seconds=length, interval_ms=summary(s), draw_ms=summary(self.draw),
                    sampled_fps=len(s)/length if s else None,
                    gt_30ms_pct=100*sum(t > 30 for t in s)/len(s) if s else None,
                    ge_60ms=sum(t >= 60 for t in s) if s else None)


class System:
    def __init__(self):
        self.rss = []
        self.zones = collections.defaultdict(list)
        self.unknown_units = self.reads = 0

    def add(self, status, thermal):
        self.reads += 1
        rss = re.search(r"(?m)^VmRSS:\s*(\d{1,12})\s+kB\s*$", status)
        if rss and int(rss[1]) > 0:
            self.rss.append(int(rss[1]) * 1024)
        for zone, value in re.findall(r"(?m)^thermal_zone(\d{1,4})\s+(-?\d{1,10})$", thermal):
            value = int(value)
            if 1000 <= value <= 180000:
                self.zones[zone].append(value / 1000)
            else:
                self.unknown_units += 1

    def report(self):
        return dict(reads=self.reads, rss_bytes=summary(self.rss),
                    thermal_zone_C={z: summary(v) for z, v in self.zones.items()} or None,
                    thermal_uninterpreted=self.unknown_units)


class Device:
    def __init__(self, serial, package):
        if package not in PACKAGES or not re.fullmatch(r"[A-Za-z0-9][A-Za-z0-9._:-]{0,127}", serial):
            raise ValueError()
        self.package = package
        self.adb = ["adb", "-s", serial]

    def read(self, command):
        try:
            result = subprocess.run([*self.adb, "shell", command], stdout=subprocess.PIPE,
                stderr=subprocess.DEVNULL, timeout=7, check=False)
            return result.stdout.decode("utf-8", "replace") if result.returncode == 0 else ""
        except (OSError, subprocess.SubprocessError):
            return ""

    def identity(self):
        return identity(self.package, self.read("dumpsys package " + self.package))

    def pid(self):
        pid = self.read("pidof " + self.package).strip()
        return pid if re.fullmatch(r"[1-9][0-9]{0,8}", pid) else None

    def system(self, pid, metrics):
        status = self.read("cat /proc/" + pid + "/status")
        if "VmRSS:" not in status:
            raw = self.read("ps -p " + pid + " -o PID,RSS")
            m = re.search(r"(?m)^\s*" + pid + r"\s+(\d+)\s*$", raw)
            status = "VmRSS: " + m[1] + " kB" if m else ""
        metrics.add(status, self.read(THERMAL))

    def gfx(self):
        return ui_times(self.read("dumpsys gfxinfo " + self.package + " framestats"))

    def surface(self):
        # No layer names leave the Stick. Query only one unambiguous package layer.
        command = ('layers=$(dumpsys SurfaceFlinger --list | grep -F ' + self.package +
                   ' | grep -F SurfaceView | grep -v -F Background); '
                   'case "$layers" in ""|*"\n"*) : ;; *) dumpsys SurfaceFlinger --latency "$layers" ;; esac')
        return surface_times(self.read(command))

    def logs(self, pid):
        return subprocess.Popen([*self.adb, "logcat", "-v", "epoch", "-T", "1", "--pid="+pid,
            "-s", "Cristal:I", "av_sync:I", "CRISTALEPG:I", "CRISTALNAV:I", "CRISTALPLAY:I",
            "UHDGLES:I", "UHDTS:I", "UHDPROGRESS:I", "UHDOUTPUT:I", "*:S"],
            stdout=subprocess.PIPE, stderr=subprocess.DEVNULL)


def read_logs(proc, metrics):
    try:
        with proc.stdout:
            for line in proc.stdout:
                if len(line) < 16384:
                    metrics.ingest(line.decode("utf-8", "replace"))
    except (OSError, ValueError):
        metrics.events["reader_failed"] = 1


def run(device, case, seconds):
    app = device.identity()
    pid = device.pid()
    if not app or not pid:
        raise ValueError("preflight")
    metrics = Metrics(app["versionCode"], pid)
    ui, video, system = Intervals(), Intervals(), System()
    monitor = device.logs(pid)
    reader = threading.Thread(target=read_logs, args=(monitor, metrics), daemon=True)
    reader.start()
    started = datetime.datetime.now(datetime.timezone.utc).isoformat(timespec="seconds")
    begin = time.monotonic()
    status = "duration_elapsed"
    next_probe = next_check = next_gfx = 0
    try:
        while time.monotonic() - begin < seconds:
            now = time.monotonic() - begin
            if now >= next_check:
                if device.pid() != pid:
                    status = "pid_changed_or_device_unavailable"
                    break
                next_check = now + 10
            if now >= next_probe:
                device.system(pid, system)
                next_probe = now + 30
            if now >= next_gfx:
                ui.add(device.gfx())
                next_gfx = now + (1 if case == "UI" else 10)
            if case != "UI":
                video.add(device.surface())
            time.sleep(max(0, min(seconds, now+1) - (time.monotonic()-begin)))
    except KeyboardInterrupt:
        status = "interrupted"
    finally:
        elapsed = time.monotonic()-begin
        logs_lost = monitor.poll() is not None or not reader.is_alive()
        if monitor.poll() is None:
            monitor.terminate()
        try:
            monitor.wait(timeout=3)
        except subprocess.TimeoutExpired:
            monitor.kill()
            monitor.wait()
        reader.join(timeout=3)
    if status == "duration_elapsed" and (device.pid() != pid or device.identity() != app):
        status = "identity_changed_or_device_unavailable"
    return dict(schema=1, **app, case=case, status=status, started_utc=started,
                requested_seconds=seconds, elapsed_seconds=elapsed,
                logcat_incomplete=bool(logs_lost or reader.is_alive() or metrics.events["reader_failed"]),
                player=metrics.report(), process=system.report(), ui_gfxinfo=ui.report(),
                video_surfaceflinger=video.report())


class SafeParser(argparse.ArgumentParser):
    def error(self, message):
        self.exit(2, "Argumentos incompletos o inválidos. Consulte --help.\n")


def main():
    p = SafeParser(description=__doc__, allow_abbrev=False)
    p.add_argument("--device", required=True, help="Serie ADB del Xiaomi ya autorizado.")
    p.add_argument("--package", required=True, choices=tuple(PACKAGES))
    p.add_argument("--case", required=True, choices=CASES)
    p.add_argument("--minutes", type=int, required=True, choices=range(1, 241), metavar="1..240")
    p.add_argument("--out", type=Path, required=True, help="Archivo local .json nuevo.")
    args = p.parse_args()
    try:
        if args.out.suffix.lower() != ".json" or args.out.exists() or not args.out.parent.is_dir():
            raise ValueError()
        result = run(Device(args.device, args.package), args.case, args.minutes*60)
        with args.out.open("x", encoding="utf-8") as target:
            json.dump(result, target, allow_nan=False, ensure_ascii=False, indent=2)
            target.write("\n")
    except (ValueError, OSError, subprocess.SubprocessError):
        print("Sin captura. Revise ADB, paquete, versión, reproducción y destino local.", file=sys.stderr)
        return 2
    partial = result["status"] != "duration_elapsed" or result["logcat_incomplete"]
    print("JSON parcial. Revise los motivos." if partial else "JSON guardado. Compruebe cobertura y campos sin muestra.")
    return 1 if partial else 0


if __name__ == "__main__":
    raise SystemExit(main())
