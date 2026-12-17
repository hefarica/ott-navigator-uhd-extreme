# LL profiles (CMAF / fMP4 / low latency)

Status: t26 implementation, statically proven and unit-tested. **On-device latency is not
measured**: there is no ADB target, so every latency number below is a policy or a test value,
never a device claim. Device measurement stays BLOCKED until a target is attached.

Ownership: this document covers `:module:ll` and the local fixtures. The player integration is
owned by `:app` (t7) — this module only exposes the profiles, the parsers and the calculator.
`docs/MODULES.md` is owned by the module-registry tasks and is not edited here.

## Profiles

Every number comes from the mechanics contract (`Mechanics.Ll`, generated from
`app/mechanics.json`); the module code carries no literal of its own.

| Profile | Media3 target offset | Catch-up speed | Use |
|---|---|---|---|
| `LlProfile.LL` | `target_offset_ll_ms` = **2500 ms** | `min_playback_speed` 0.97 .. `max_playback_speed` 1.03 | low-latency CMAF/fMP4 playback |
| `LlProfile.STABLE` | `target_offset_stable_ms` = **9000 ms** | same 0.97 .. 1.03 | stable live fallback |

`LiveConfigFactory.liveConfiguration(profile)` returns the Media3
`MediaItem.LiveConfiguration` (`targetOffsetMs`, `minPlaybackSpeed`, `maxPlaybackSpeed`).
Media3 1.4.1 models these settings on `MediaItem.LiveConfiguration`; the newer player-level
`LiveConfiguration` type does not exist in this version. `liveMediaItem(url, profile)` is the
convenience that attaches the configuration to a `MediaItem` for the app.

The low-latency **target** is `< 6 s`, recorded as `Mechanics.Ll.target_latency_ms` = **6000 ms**.
It is a policy target for the app and the tests; it is **not** a measured device latency.

## Latency model

`LatencyCalculator` computes `latency = manifest live edge - player position`:

- **HLS**: the edge is derived from `#EXT-X-MEDIA-SEQUENCE` + `#EXT-X-TARGETDURATION` + the
  declared `#EXTINF` durations (`edge = sequence * targetDuration + windowSeconds`).
- **DASH**: the edge is derived from the MPD `availabilityStartTime` and the caller's wall clock
  (`latency = now - availabilityStartTime - position`).

The result is `LatencyResult.Known(latencyMs, withinTarget)` (where `withinTarget` compares with
the 6 s target) or an explicit `LatencyResult.Unknown(reason)`. The calculator returns Unknown,
never a guess, when: the HLS playlist is finished (`#EXT-X-ENDLIST`), it uses `#EXT-X-PART`
(LL-HLS partial data this short-segment calculator does not model), it lacks
`#EXT-X-MEDIA-SEQUENCE` or `#EXT-X-TARGETDURATION`, it declares no segments, the DASH MPD has no
`availabilityStartTime`, the clock is before the availability start, the position is negative, or
the position is ahead of the computed edge.

## Local fixtures (test-only, own-origin)

Generator: `app/port/tools/fixtures/gen_ll_fixtures.py`. It produces all three sets from ffmpeg
lavfi sources (`testsrc2` + `sine`), records SHA-256 + size of every file in
`FIXTURES.sha256`, and writes `FIXTURES.txt` with the exact ffmpeg version, the exact commands
and the regeneration command. The set is **test-only** (`:module:ll/src/test/resources/fixtures`)
and therefore never enters the APK. No provider URL exists in any fixture (the test asserts it).

Recorded ffmpeg: `ffmpeg version 8.0.1-full_build-www.gyan.dev` (binary on PATH when generated).
The hashes are pinned to that build and those exact commands; another ffmpeg build can encode
different bytes. Regenerate from the workspace root:

```
python app/port/tools/fixtures/gen_ll_fixtures.py
```

| Set | Content | Files | Size |
|---|---|---|---|
| `hls_fmp4/` | HLS + fMP4/CMAF, `-hls_segment_type fmp4 -hls_time 2 -hls_list_size 6`; 8 segments on disk, playlist lists the 6-entry window (media sequence 2); `EXT-X-MAP` init.mp4 | 10 | 530,421 B |
| `dash/` | DASH, `-f dash -seg_duration 2 -use_template 1 -use_timeline 1`; static MPD, video template 8 x 2 s, audio template 9 segments; init + `chunk-*.m4s` | 20 | 532,844 B |
| `ll_short/` | **short-segment approximation** of low latency: 1 s GOP, `-hls_time 1 -hls_list_size 12`; 16 segments on disk, playlist lists the 12-entry window (media sequence 4) | 18 | 536,913 B |

All three use `-movflags +frag_keyframe+empty_moov+default_base_moof` and H.264/AAC (codecs
Media3 already supports). Fixture manifest: 48 rows / 1,600,178 B; `FIXTURES.sha256` SHA-256
`D70DBC5105BF75895FB204B4195097664391654622FB6DEEF5561B6FD8CBCD1C` (regeneration is expected to
reproduce it with the same ffmpeg build).

### Why `ll_short` is not LL-HLS/LL-DASH

shaka-packager is **not installed** on this host, so no true LL-HLS (`EXT-X-PART`,
`EXT-X-PRELOAD-HINT`) or LL-DASH (`availabilityTimeOffset`) variant could be pinned with a
reproducible hash. Per the task brief the LL variant is therefore a **short-segment
approximation**: smaller segments and a larger playlist window, explicitly labelled as such in
`FIXTURES.txt` and in the tests. It must never be described as true low-latency signaling.

## Tests

`:module:ll:testDebugUnitTest` runs:

- `FixtureManifestTest` — re-hashes the fixture manifest (48 rows), proves a tampered digest or a
  missing file is reported, checks the ffmpeg version/regeneration/LL caveat metadata and that no
  fixture references a remote origin.
- `HlsManifestTest` — parses the generated HLS/LL playlists: fMP4 `EXT-X-MAP`, target duration,
  media sequence, 6/12-entry window, on-disk segment counts, `styp`/`ftyp` boxes, no
  `EXT-X-PART` in the short-segment set; parser edge cases.
- `DashManifestTest` — parses the generated MPD: static fMP4 presentation, `SegmentTemplate`
  init/media templates, `SegmentTimeline` counts (8 video / 9 audio), 2 s segments, segments on
  disk, dynamic-MPD parsing path.
- `LatencyCalculatorTest` — known latencies at/inside/outside the 6 s target and every explicit
  Unknown path (ENDLIST, PART, missing sequence/target/segments, missing availability, clock
  before availability, position ahead).
- `LiveConfigFactoryTest` — exact Media3 `LiveConfiguration` output (2500 ms / 0.97 .. 1.03,
  stable 9000 ms), sourced from `Mechanics.Ll`.

The provider TS/m3u8 path is untouched: this module never fetches anything, all fixtures are
local, and `:app` is not modified by t26.

## Pending (BLOCKED until a device exists)

1. Measure real end-to-end LL latency (manifest edge to presented frame) on the Mi TV Stick 4K and
   the Fire TV Stick 4K; compare with the 6 s target.
2. Measure `LiveConfiguration` catch-up behaviour (speed changes, rebuffer recovery) on-device.
3. If shaka-packager is installed and pinned later, add true LL-HLS/LL-DASH fixtures with their
   own hashes and re-run the manifest/latency tests against them.
