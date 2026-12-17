"""Drive the same Scene -> Vision -> Governor as the 50 fps desktop loop.
No Android device or service required. Run after tests/vision.sh.
Usage: python3 tests/transitions.py /path/to/build/qa917 vision-jvm scenes.json
"""
from pathlib import Path
import json, os, random, subprocess, sys

assets, classes, dest = sys.argv[1:]
def image(y, noise=0, green=False):
    rng = random.Random(921)
    rgba = bytearray()
    for _ in range(32*18):
        v = y + rng.randint(-noise, noise)
        rgba.extend((v-24 if green else v, v+16 if green else v,
                     v-20 if green else v, 255))
    return rgba

def run(samples):
    proc = subprocess.run(["java", "-cp", classes + os.pathsep + os.environ["JSON_JAR"],
        "cristal.krystal.VisionChecks", assets, "trace"], input=b"".join(samples),
        stdout=subprocess.PIPE, check=True, timeout=30)
    events = [json.loads(line) for line in proc.stdout.splitlines()]
    assert len(events) == 18
    assert [e["script_updates"] for e in events[::6]] == [1, 2, 3]
    assert all(not(e["mask"] & (4|32|64)) for e in events)
    return [events[i] for i in [5,11,17]]

series = [image(154), image(48, 6), image(133, 6, True)]
a, b, c = result = run(series)
assert result == run(series)
assert b["cut"] and c["cut"] and b["variance"] > a["variance"]
assert b["denoise"] > a["denoise"] and b["sharp"] < a["sharp"]
assert b["mask"] & 1 and c["flags"] & 16 and not (c["mask"] & 1)
Path(dest).write_text(json.dumps({"source":"synthetic 32x18, P3 50 fps, virtual 6 ms",
    "order":["uniform","noisy shadows","green"], "events":result}, indent=2) + "\n")
print("PASS same three scenes twice, shadow cleanup and turf veto",
      [(e["mask"],e["denoise"],e["sharp"]) for e in result])
