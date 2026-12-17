"""Generate the local CMAF/fMP4/DASH fixtures for :module:ll.

Everything is produced from ffmpeg's own lavfi sources (testsrc2 + sine), so no provider or
network content is involved. Three sets are written into the module's test resources:

  hls_fmp4   HLS with fMP4/CMAF segments: -hls_segment_type fmp4 -hls_time 2 -hls_list_size 6
  dash       DASH: -f dash -seg_duration 2 -use_template 1 -use_timeline 1
  ll_short   SHORT-SEGMENT APPROXIMATION of low latency (1 s segments, 12-entry window).
             It is NOT LL-HLS/LL-DASH: shaka-packager is not installed, so no EXT-X-PART or
             LL-DASH tags are emitted or claimed; docs/LL_PROFILES.md says so explicitly.

For every generated file the script records SHA-256 and size in FIXTURES.sha256, and writes
FIXTURES.txt with the exact ffmpeg version, the exact commands and the regeneration command.

Regenerate from the workspace root:
    python app/port/tools/fixtures/gen_ll_fixtures.py

Disk guard: refuses to run when the free space on the output drive is below 2 GB and fails when
the generated set exceeds 20 MB (the committed fixtures are test-only and never enter the APK).
"""
import hashlib
import os
import shutil
import subprocess
import sys

HERE = os.path.dirname(os.path.abspath(__file__))
PORT = os.path.dirname(os.path.dirname(HERE))  # app/port
OUTPUT = os.path.join(PORT, "module", "ll", "src", "test", "resources", "fixtures")

DISK_FLOOR_BYTES = 2 * 1024 * 1024 * 1024
MAX_OUTPUT_BYTES = 20 * 1024 * 1024

SOURCE = [
    "-f", "lavfi", "-i", "testsrc2=size=160x90:rate=25",
    "-f", "lavfi", "-i", "sine=frequency=440:sample_rate=48000",
    "-t", "16",
    "-fflags", "+bitexact", "-flags:v", "+bitexact", "-flags:a", "+bitexact",
    "-map_metadata", "-1",
    "-map", "0:v:0", "-map", "1:a:0",
]

ENCODE = [
    "-c:v", "libx264", "-preset", "veryfast", "-profile:v", "main",
    "-pix_fmt", "yuv420p", "-b:v", "200k", "-g", "50",
    "-c:a", "aac", "-b:a", "64k",
]

FRAGMENT = ["-movflags", "+frag_keyframe+empty_moov+default_base_moof"]

HLS_FMP4 = FRAGMENT + [
    "-f", "hls",
    "-hls_time", "2", "-hls_list_size", "6",
    "-hls_segment_type", "fmp4",
    "-hls_fmp4_init_filename", "init.mp4",
    "-hls_segment_filename", "seg_%03d.m4s",
    # Relative on purpose: the HLS muxer resolves the init name against its working directory,
    # so run() passes cwd=<fixtures>/hls_fmp4 and the files land next to the playlist.
    "index.m3u8",
]

DASH = FRAGMENT + [
    "-f", "dash",
    "-seg_duration", "2", "-use_template", "1", "-use_timeline", "1",
    "-init_seg_name", "init-$RepresentationID$.m4s",
    "-media_seg_name", "chunk-$RepresentationID$-$Number$.m4s",
    "-adaptation_sets", "id=0,streams=v id=1,streams=a",
    # Relative on purpose: the DASH muxer resolves init/media names against its working
    # directory, so run() passes cwd=<fixtures>/dash and the segments land next to the MPD.
    "manifest.mpd",
]

LL_SHORT = FRAGMENT + [
    # 1 s GOP + 1 s segments: the short-segment approximation of low latency.
    "-g", "25", "-keyint_min", "25", "-sc_threshold", "0",
    "-f", "hls",
    "-hls_time", "1", "-hls_list_size", "12",
    "-hls_segment_type", "fmp4",
    "-hls_fmp4_init_filename", "init.mp4",
    "-hls_segment_filename", "seg_%03d.m4s",
    # Relative on purpose, see HLS_FMP4.
    "index.m3u8",
]

SETS = ["hls_fmp4", "dash", "ll_short"]


def free_bytes(path):
    probe = path
    while not os.path.exists(probe):
        parent = os.path.dirname(probe)
        if parent == probe:
            break
        probe = parent
    return shutil.disk_usage(probe).free


def sha256_of(path):
    digest = hashlib.sha256()
    with open(path, "rb") as fh:
        for chunk in iter(lambda: fh.read(1024 * 1024), b""):
            digest.update(chunk)
    return digest.hexdigest()


def run(ffmpeg, args, cwd=None):
    command = [ffmpeg] + SOURCE + ENCODE + args
    print("run: " + " ".join(command) + ("  (cwd=%s)" % cwd if cwd else ""))
    result = subprocess.run(
        command, stdout=subprocess.PIPE, stderr=subprocess.STDOUT, text=True, cwd=cwd
    )
    if result.returncode != 0:
        print(result.stdout[-4000:])
        raise SystemExit("ffmpeg failed with exit code %d" % result.returncode)


def main():
    ffmpeg = os.environ.get("FFMPEG") or shutil.which("ffmpeg")
    if not ffmpeg:
        raise SystemExit("ffmpeg not found; pass FFMPEG=<path to ffmpeg> or put it on PATH")
    free_before = free_bytes(OUTPUT)
    if free_before < DISK_FLOOR_BYTES:
        raise SystemExit("free space below the 2 GB floor: %d bytes" % free_before)

    if os.path.isdir(OUTPUT):
        shutil.rmtree(OUTPUT)
    for name in SETS:
        os.makedirs(os.path.join(OUTPUT, name), exist_ok=True)

    version = subprocess.run([ffmpeg, "-version"], stdout=subprocess.PIPE, text=True).stdout.splitlines()[0]
    run(ffmpeg, HLS_FMP4, cwd=os.path.join(OUTPUT, "hls_fmp4"))
    run(ffmpeg, DASH, cwd=os.path.join(OUTPUT, "dash"))
    run(ffmpeg, LL_SHORT, cwd=os.path.join(OUTPUT, "ll_short"))

    files = []
    total = 0
    for root, _dirs, names in os.walk(OUTPUT):
        for name in sorted(names):
            if name in ("FIXTURES.sha256", "FIXTURES.txt"):
                continue
            full = os.path.join(root, name)
            rel = os.path.relpath(full, OUTPUT).replace(os.sep, "/")
            digest = sha256_of(full)
            size = os.path.getsize(full)
            total += size
            files.append((rel, digest, size))
    if total > MAX_OUTPUT_BYTES:
        raise SystemExit("fixtures exceed the 20 MB cap: %d bytes" % total)

    with open(os.path.join(OUTPUT, "FIXTURES.sha256"), "w", encoding="utf-8", newline="\n") as fh:
        fh.write("# sha256<TAB>size_bytes<TAB>path - generated by tools/fixtures/gen_ll_fixtures.py\n")
        for rel, digest, size in files:
            fh.write("%s\t%d\t%s\n" % (digest, size, rel))

    def command_line(args):
        return "ffmpeg " + " ".join(SOURCE + ENCODE + args)

    notes = [
        "UHD Extreme :module:ll local fixtures",
        "ffmpeg: " + version,
        "ffmpeg binary: " + ffmpeg,
        "",
        "hls_fmp4: HLS with fMP4/CMAF segments (-hls_segment_type fmp4 -hls_time 2 -hls_list_size 6).",
        "dash: DASH (-f dash -seg_duration 2 -use_template 1 -use_timeline 1).",
        "ll_short: SHORT-SEGMENT APPROXIMATION of low latency (1 s segments, 12-entry window).",
        "  It is NOT LL-HLS/LL-DASH: shaka-packager is not installed, so this fixture carries no",
        "  EXT-X-PART/LL-DASH tags and must never be described as true LL. See docs/LL_PROFILES.md.",
        "",
        "The hashes in FIXTURES.sha256 are pinned to the ffmpeg build above and these exact",
        "commands; another ffmpeg build may encode different bytes. Sources are ffmpeg lavfi",
        "testsrc2 + sine only, so every fixture is local/own-origin.",
        "",
        "REGENERATE (workspace root): python app/port/tools/fixtures/gen_ll_fixtures.py",
        "",
        "COMMANDS:",
        "(each command runs with cwd=<fixtures>/<set> so the init/segment files land there)",
        command_line(HLS_FMP4),
        command_line(DASH),
        command_line(LL_SHORT),
        "",
        "FILES: %d, total bytes: %d" % (len(files), total),
    ]
    with open(os.path.join(OUTPUT, "FIXTURES.txt"), "w", encoding="utf-8", newline="\n") as fh:
        fh.write("\n".join(notes) + "\n")

    free_after = free_bytes(OUTPUT)
    print("fixtures: %d files, %d bytes (%.2f MiB)" % (len(files), total, total / (1024 * 1024)))
    print("free before: %.2f GB, after: %.2f GB" % (free_before / 1024 ** 3, free_after / 1024 ** 3))
    for rel, digest, size in files:
        print("%s\t%d\t%s" % (digest, size, rel))


if __name__ == "__main__":
    sys.exit(main())
