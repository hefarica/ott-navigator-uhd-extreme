"""One on-device polling loop. The network must not pace reads of the layer's 128-entry history."""
import re
import shlex
import subprocess


def capture(adb, serial, layer):
    tag = layer.split('#')[-1]
    if not re.fullmatch(r'[0-9]+', tag):
        raise ValueError("invalid layer")
    # A single invocation avoids separate ADB round trips that can exceed 128/60 seconds.
    # Keep only the row bound to this BLAST id. The app and mode are not modified.
    cmd = (
        "i=0; until [ \"$i\" -ge 65 ]; do "
        "echo BEGIN_FRAME_HISTORY; dumpsys SurfaceFlinger --latency " + shlex.quote(layer) + "; "
        "echo BEGIN_LAYER; dumpsys SurfaceFlinger | grep -A1 -E '[(]BLAST[)]#" + tag +
        "([^0-9]|$)' | grep -E 'CLIENT|DEVICE|SIDEBAND'; "
        "i=$((i+1)); sleep 0.55; done")
    raw = subprocess.run([adb, "-s", serial, "exec-out", cmd], timeout=64, capture_output=True, check=True)
    batches = raw.stdout.decode("utf8","replace").split("BEGIN_FRAME_HISTORY")
    for batch in batches[1:]:
        frames, separator, modes = batch.partition("BEGIN_LAYER")
        if not separator:
            raise ValueError("incomplete batch")
        yield frames.splitlines(), modes
