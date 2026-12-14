"""Capture an already-playing F1. No installation, input, provider access, or mode change."""
import argparse
import hashlib
import json
from pathlib import Path
import re
import shlex
import subprocess
import sys

import timeline
import traceclock
from verify import check
sys.path.insert(0, str(Path(__file__).resolve().parents[1]))
import reference as ref

EXPECTED = "c078bde043c56db59e73414846bce89fb9dc626b1cd5f962aff00cd14b3a03ee"
CONFIG = """buffers { size_kb: 12288 fill_policy: RING_BUFFER }
data_sources { config { name: "android.surfaceflinger.frametimeline" } }
data_sources { config { name: "linux.ftrace" ftrace_config { atrace_apps: "%s" atrace_categories: "view" } } }
duration_ms: 42000
""" % ref.PACKAGE


def samples(raw, start, end):
    result = []
    for line in raw.splitlines():
        row = {}
        for key, value in re.findall(r"(\w+)=([\w.+\-]+)", line):
            if key in ("run", "seq", "elapsed", "mode", "ptsUs", "targetReleaseNs",
                       "metadataNs", "sampledNs", "drops"):
                row[key] = int(value)
            elif key in ("fps", "hz", "declared", "issued", "previousEstimate"):
                row[key] = float(value)
            elif key in ("origin", "match"):
                row[key] = value
        if "seq" in row and start <= row["sampledNs"] < end:
            result.append(row)
    return result


def capture(adb, serial, output, sha):
    def shell(cmd):
        run = subprocess.run([adb, "-s", serial, "shell", cmd], timeout=15,
                             check=True, capture_output=True)
        return run.stdout.decode("utf-8", "replace").strip()

    def identity():
        uid = shell("pm list packages -U --user 0 " + ref.PACKAGE)
        row = shell("run-as " + ref.PACKAGE + " grep 'name=.recent.' shared_prefs/crystal-tv.xml")
        key = re.search(r'name="recent">(\d+)[,<]', row)
        check(shell("am get-current-user") == "0" and key and
              re.fullmatch("package:" + re.escape(ref.PACKAGE) + r" uid:\d+", uid),
              "cannot confirm account and selection")
        return uid, key[1], shell("pidof " + ref.PACKAGE)

    check(re.fullmatch("[a-f0-9]{64}", sha) and ref.installed_hash(shell) == sha, "unexpected build")
    before = identity()
    check(before[2].isdecimal(), "one active player required")
    output.mkdir(mode=0o700, parents=True, exist_ok=False)
    cmd = "printf '%s' " + shlex.quote(CONFIG) + " | perfetto --txt -c - -o - 2>/dev/null"
    artifact = output / "private.perfetto-trace"
    with artifact.open("xb") as target:
        recorder = subprocess.Popen([adb, "-s", serial, "exec-out", cmd], stdout=target)
        try:
            report = ref.bound_measurement(shell, 3, detail=True,
                batch=lambda layer: timeline.capture(adb, serial, layer))
        finally:
            recorder.wait(timeout=50)
    check(identity() == before and report["apkSha256"] == sha, "process or selection changed")
    report.update(sameRecent=True, uidUnchanged=True, sessionId="F1")
    windows = report["windows"]
    check(len(windows) == 3 and all("startNs" in w for w in windows), "missing surface intervals")
    raw = shell("logcat -d -v raw --pid=" + before[2] + " -s UHDAFR:I | tail -100")
    report["samples"] = samples(raw, windows[0]["startNs"], windows[-1]["endNs"])
    data = artifact.read_bytes()
    report["trace"] = dict(exit=recorder.returncode, bytes=len(data), sha256=hashlib.sha256(data).hexdigest(),
                           containsMetadata=b"Cristal.E1.VideoMetadata" in data, packetHeader=data.startswith(b"\x0a"))
    report["trace"]["clock"] = traceclock.verify_clock(data, report)
    (output / "F1.json").write_text(json.dumps(report, allow_nan=False), encoding="utf-8")


if __name__ == "__main__":
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--adb", default="adb")
    parser.add_argument("--serial", required=True)
    parser.add_argument("--out", type=Path, required=True)
    parser.add_argument("--sha256", default=EXPECTED, help="Digest of an independently audited F1 build")
    args = parser.parse_args()
    capture(args.adb, args.serial, args.out, args.sha256)
