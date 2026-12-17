#!/usr/bin/env python3
"""LAN fixtures for the OTT Navigator UHD Extreme device harness.

Serves, from one process:

  /live.ts        an endless MPEG-TS stream (the base TS file is looped forever,
                  paced to its own bitrate so the device sees a live-ish feed)
  /live.m3u8      a rolling live HLS playlist (window=4 by default) over the
                  segments generated next to the base file
  /seg/<n>.ts     the HLS segments addressed by media sequence number
  /health         JSON health/statistics
  /stats          JSON counters

Only the Python standard library is used. It is a test fixture, not a product:
bind it to the LAN interface only for the duration of a device run.

Usage:
  python server.py --port 18080 --media-dir media --window 4 --rate 1.0
"""

from __future__ import annotations

import argparse
import json
import os
import re
import sys
import threading
import time
from http.server import BaseHTTPRequestHandler, ThreadingHTTPServer
from pathlib import Path

TS_PACKET = 188
CHUNK = 65536


class FixtureState:
    def __init__(self, media_dir: Path, window: int, rate: float) -> None:
        self.media_dir = media_dir
        self.window = window
        self.rate = rate
        self.started = time.monotonic()
        self.lock = threading.Lock()
        self.requests = 0
        self.bytes_sent = 0
        self.ts_clients = 0
        self.hls_clients = 0
        self.base = self._load_base()
        self.segments = self._load_segments()
        self.target_duration = self._load_target_duration()

    def _load_base(self) -> bytes:
        path = self.media_dir / "base.ts"
        if not path.is_file():
            raise SystemExit(f"missing base TS: {path} (run generate-media.ps1 first)")
        data = path.read_bytes()
        if len(data) % TS_PACKET:
            data = data[: len(data) - (len(data) % TS_PACKET)]
        if not data:
            raise SystemExit(f"empty base TS: {path}")
        return data

    def _load_segments(self) -> list[Path]:
        paths = sorted(self.media_dir.glob("seg*.ts"))
        paths = [p for p in paths if p.is_file() and p.stat().st_size > 0]
        if not paths:
            raise SystemExit(f"no seg*.ts files in {self.media_dir} (run generate-media.ps1 first)")
        return paths

    def _load_target_duration(self) -> float:
        durations = []
        idx = self.media_dir / "index.m3u8"
        if idx.is_file():
            for line in idx.read_text(encoding="utf-8", errors="replace").splitlines():
                m = re.match(r"#EXTINF:([0-9.]+)", line.strip())
                if m:
                    durations.append(float(m.group(1)))
        if durations:
            return max(2.0, float(round(max(durations) + 0.5)))
        return 2.0

    def media_sequence(self) -> int:
        elapsed = time.monotonic() - self.started
        return int(elapsed / self.target_duration)

    def count(self, name: str) -> None:
        with self.lock:
            self.requests += 1
            if name == "ts":
                self.ts_clients += 1
            elif name == "hls":
                self.hls_clients += 1

    def add_bytes(self, n: int) -> None:
        with self.lock:
            self.bytes_sent += n


class Handler(BaseHTTPRequestHandler):
    protocol_version = "HTTP/1.1"
    state: FixtureState  # set by main()

    # Keep the console usable when clients disconnect mid-stream.
    def log_message(self, fmt: str, *args) -> None:  # noqa: A003 - stdlib signature
        sys.stdout.write("%s - %s\n" % (self.address_string(), fmt % args))
        sys.stdout.flush()

    def _send_json(self, payload: dict, status: int = 200) -> None:
        body = json.dumps(payload).encode("utf-8")
        self.send_response(status)
        self.send_header("Content-Type", "application/json")
        self.send_header("Content-Length", str(len(body)))
        self.send_header("Cache-Control", "no-store")
        self.end_headers()
        self.wfile.write(body)

    def _send_text(self, text: str, content_type: str) -> None:
        body = text.encode("utf-8")
        self.send_response(200)
        self.send_header("Content-Type", content_type)
        self.send_header("Content-Length", str(len(body)))
        self.send_header("Cache-Control", "no-store")
        self.end_headers()
        self.wfile.write(body)

    def do_GET(self) -> None:  # noqa: N802 - stdlib signature
        path = self.path.split("?", 1)[0]
        if path in ("/", "/health"):
            self.state.count("health")
            uptime = time.monotonic() - self.state.started
            self._send_json(
                {
                    "status": "ok",
                    "uptimeSeconds": round(uptime, 3),
                    "mediaDir": str(self.state.media_dir),
                    "segments": len(self.state.segments),
                    "targetDuration": self.state.target_duration,
                    "window": self.state.window,
                    "rate": self.state.rate,
                    "requests": self.state.requests,
                    "bytesSent": self.state.bytes_sent,
                    "tsClients": self.state.ts_clients,
                    "hlsClients": self.state.hls_clients,
                }
            )
            return
        if path == "/stats":
            self._send_json(
                {
                    "requests": self.state.requests,
                    "bytesSent": self.state.bytes_sent,
                    "tsClients": self.state.ts_clients,
                    "hlsClients": self.state.hls_clients,
                }
            )
            return
        if path == "/live.m3u8":
            self.state.count("hls")
            self._send_text(self._playlist(), "application/vnd.apple.mpegurl")
            return
        if path == "/live.ts":
            self.state.count("ts")
            self._stream_ts()
            return
        m = re.match(r"^/seg/(\d+)\.ts$", path)
        if m:
            self.state.count("hls")
            self._send_segment(int(m.group(1)))
            return
        self.send_error(404, "not found")

    def do_HEAD(self) -> None:  # noqa: N802 - stdlib signature
        if self.path.split("?", 1)[0] == "/live.ts":
            self.send_response(200)
            self.send_header("Content-Type", "video/mp2t")
            self.send_header("Cache-Control", "no-store")
            self.send_header("Connection", "close")
            self.end_headers()
            return
        self.send_error(404, "not found")

    def _playlist(self) -> str:
        seq = self.state.media_sequence()
        first = max(0, seq - self.state.window + 1)
        lines = [
            "#EXTM3U",
            "#EXT-X-VERSION:3",
            "#EXT-X-TARGETDURATION:%d" % int(self.state.target_duration),
            "#EXT-X-MEDIA-SEQUENCE:%d" % first,
            "#EXT-X-INDEPENDENT-SEGMENTS",
        ]
        count = len(self.state.segments)
        for media_seq in range(first, seq + 1):
            idx = media_seq % count
            # The fixture loops the same segment files. Declare the wrap as a
            # discontinuity so a player resets its timeline instead of guessing.
            if idx == 0 and media_seq != first:
                lines.append("#EXT-X-DISCONTINUITY")
            # Segment durations are nominally target_duration; the fixture keeps
            # the playlist valid rather than claiming exact per-segment timing.
            lines.append("#EXTINF:%.3f," % self.state.target_duration)
            lines.append("/seg/%d.ts" % media_seq)
        return "\n".join(lines) + "\n"

    def _send_segment(self, media_seq: int) -> None:
        count = len(self.state.segments)
        path = self.state.segments[media_seq % count]
        try:
            body = path.read_bytes()
        except OSError as exc:
            self.send_error(500, "segment read failed: %s" % exc)
            return
        self.send_response(200)
        self.send_header("Content-Type", "video/mp2t")
        self.send_header("Content-Length", str(len(body)))
        self.send_header("Cache-Control", "no-store")
        self.end_headers()
        try:
            self.wfile.write(body)
            self.state.add_bytes(len(body))
        except OSError:
            pass

    def _stream_ts(self) -> None:
        data = self.state.base
        # Pace to one times the source bitrate when --rate 1.0.
        duration = 12.0
        meta = self.state.media_dir / "meta.json"
        if meta.is_file():
            try:
                duration = max(0.5, float(json.loads(meta.read_text(encoding="utf-8")).get("durationSeconds", duration)))
            except (OSError, ValueError):
                pass
        bytes_per_second = len(data) / duration
        self.send_response(200)
        self.send_header("Content-Type", "video/mp2t")
        self.send_header("Cache-Control", "no-store")
        self.send_header("Connection", "close")
        self.end_headers()
        offset = 0
        sent = 0
        started = time.monotonic()
        try:
            while True:
                chunk = data[offset:offset + CHUNK]
                offset += len(chunk)
                if offset >= len(data):
                    offset = 0
                self.wfile.write(chunk)
                self.wfile.flush()
                sent += len(chunk)
                self.state.add_bytes(len(chunk))
                if self.state.rate > 0:
                    target = started + (sent / bytes_per_second) / self.state.rate
                    delay = target - time.monotonic()
                    if delay > 0:
                        time.sleep(min(delay, 1.0))
        except OSError:
            return


def main(argv: list[str]) -> int:
    parser = argparse.ArgumentParser(description="OTT Navigator UHD Extreme LAN fixtures")
    parser.add_argument("--host", default="0.0.0.0")
    parser.add_argument("--port", type=int, default=18080)
    parser.add_argument("--media-dir", default="media")
    parser.add_argument("--window", type=int, default=4)
    parser.add_argument("--rate", type=float, default=1.0, help="1.0 = source bitrate, 0 = unthrottled")
    parser.add_argument("--exit-after", type=float, default=0.0, help="stop after N seconds (0 = run until killed)")
    args = parser.parse_args(argv)

    media_dir = Path(args.media_dir).resolve()
    if not media_dir.is_dir():
        print("media dir not found: %s" % media_dir, file=sys.stderr)
        return 1
    state = FixtureState(media_dir, max(1, args.window), args.rate)
    Handler.state = state
    httpd = ThreadingHTTPServer((args.host, args.port), Handler)
    httpd.daemon_threads = True
    print(
        "fixtures listening on http://%s:%d  media=%s segments=%d targetDuration=%s"
        % (args.host, args.port, media_dir, len(state.segments), state.target_duration),
        flush=True,
    )
    if args.exit_after > 0:
        timer = threading.Timer(args.exit_after, httpd.shutdown)
        timer.daemon = True
        timer.start()
    try:
        httpd.serve_forever(poll_interval=0.2)
    except KeyboardInterrupt:
        pass
    finally:
        httpd.server_close()
    return 0


if __name__ == "__main__":
    raise SystemExit(main(sys.argv[1:]))


