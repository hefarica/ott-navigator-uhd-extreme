"""Medición local en Linux, con XML y M3U sintéticos. No abre conexiones de red."""
import gzip
import json
from pathlib import Path
import resource
import tempfile
import time
import epg_adapter as app

TARGET = 200 * 1024 * 1024
COUNT = 28_000
NOW = 1797429600  # 2026-12-16 14:00 UTC

def fixture(path):
    with gzip.open(path, "wb", compresslevel=1) as out:
        out.write(b"<?xml version='1.0' encoding='UTF-8'?><tv>")
        for i in range(COUNT):
            out.write(("<channel id='c%d'><display-name>Canal %d</display-name></channel>" % (i,i)).encode())
        for i in range(COUNT):
            day = "20261216" if i % 2 else "20261217"
            header = ("<programme channel='c%d' start='%s143000 Z' stop='%s153000 Z'><title>Demo</title><desc>" % (i, day, day)).encode()
            out.write(header + b"a"*7200 + b"</desc></programme>")
        remaining = TARGET - 5 - out.tell()
        assert remaining >= 0
        while remaining:
            n = min(remaining,65536)
            out.write(b" "*n)
            remaining -= n
        out.write(b"</tv>")
        assert out.tell() == TARGET

if __name__ == "__main__":
    with tempfile.TemporaryDirectory() as directory:
        root = Path(directory)
        xml, playlist = root / "fixture.gz", root / "fixture.m3u"
        fixture(xml)
        with playlist.open("w",encoding="utf-8") as out:
            out.write("#EXTM3U\n")
            for i in range(COUNT):
                out.write(f'#EXTINF:-1 tvg-id="c{i}",Canal {i}\n/live/test/example/{i}.ts\n')
        begin = time.perf_counter()
        with xml.open("rb") as stream:
            stats = app.import_guide(stream, root / "guide.db", playlist, NOW)
        stats.update(synthetic=True, environment="Linux Python only", run_ms=int((time.perf_counter()-begin)*1000),
                     process_peak_rss_kib=resource.getrusage(resource.RUSAGE_SELF).ru_maxrss)
        assert stats["bytes"] == TARGET
        assert stats["mapped"] == COUNT and stats["covered_12h"] == COUNT // 2 and not stats["meets_80_pct"]
        print(json.dumps(stats))
