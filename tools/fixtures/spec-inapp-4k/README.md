# SPEC-INAPP-4K — deterministic local fixtures (t166)

Local-only fixture set for the SPEC-INAPP-4K acceptance ladder. **No UI/player was run; no
provider/VPS/network used.** These are synthetic test charts, not visual-quality evidence.

## Reproduce

```powershell
pwsh -NoProfile -File app/port/tools/fixtures/spec-inapp-4k/generate.ps1
```

The script needs `ffmpeg`/`ffprobe` (auto-detected or `-Ffmpeg <path>`) and writes
`media/*.ts`, `media/manifest.json`, `media/MANIFEST.sha256`. Each clip is **10 s**,
25 fps, H.264 (or HEVC Main10 for HDR), MPEG-TS with AAC silence. Encoding uses `-crf 10`
for high-fidelity edges; the measured bitrate is lower than a motion clip because the chart
is intentionally static.

## Fixtures

| file | pixels | SAR / DAR | codec / pix_fmt | field | duration | measured bitrate | SHA-256 (first 16) |
|---|---|---:|---|---|---:|---:|---|
| `480p_4x3_sar8-9.ts` | 720×480 | **8:9 / 4:3** | h264 / yuv420p | progressive | 10.021 s | 222,868 bps | `96a0660bbc5573c8` |
| `576p_sar16-15.ts` | 720×576 | **16:15 / 4:3** | h264 / yuv420p | progressive | 10.021 s | 233,224 bps | `066510bbc9261dc4` |
| `720p_sdr.ts` | 1280×720 | 1:1 / 16:9 | h264 / yuv420p | progressive | 10.021 s | 251,233 bps | `eb426ecf6b586fb0` |
| `1080p_sdr.ts` | 1920×1080 | 1:1 / 16:9 | h264 / yuv420p | progressive | 10.021 s | 286,652 bps | `d3a8401945f7e5b9` |
| `1440p_sdr.ts` | 2560×1440 | 1:1 / 16:9 | h264 / yuv420p | progressive | 10.021 s | 322,971 bps | `c65adddf5437b118` |
| `2160p_sdr.ts` | 3840×2160 | 1:1 / 16:9 | h264 / yuv420p | progressive | 10.021 s | 449,188 bps | `8747cce29b2d7e81` |
| `1080i_sdr.ts` | 1920×1080 | 1:1 / 16:9 | h264 / yuv420p | **top-field-first (tt)** | 10.021 s | 303,911 bps | `3cd62bdce38794ae` |
| `720p_hdr10_pq_bt2020.ts` | 1280×720 | 1:1 / 16:9 | **hevc Main10 / yuv420p10le** | progressive | 10.021 s | 158,334 bps | `2e77d6edbea73a98` |

HDR metadata (verified with ffprobe; `media/hdr-metadata.txt`):
`color_primaries=bt2020`, `color_transfer=smpte2084` (PQ), `color_space=bt2020nc`,
`profile=Main 10`, `pix_fmt=yuv420p10le`. The SDR pair is `720p_sdr.ts` (H.264 8-bit, unknown
color tags). HDR static metadata is declared by the muxed stream; no display/HDR claim is made.

## Patterns

Every clip contains:
- a 64-px-class **grid** (white @0.25) for contour/geometry;
- a synthetic **face** block (skin tone `#8D5524`, eyes/mouth) and three skin patches
  (`#E0AC69`, `#8D5524`, `#4A2C2A`) for skin-tone/overshoot inspection;
- high-contrast **text** labels (`SPEC-INAPP-4K`, profile/SAR, `TEXT EDGE / GRID / SKIN`).

Evidence frames: `evidence/frame-480p_4x3_sar8-9.png`,
`evidence/frame-1080p_sdr.png`, `evidence/frame-2160p_sdr.png`. They are screenshots of the
fixtures themselves, not a player or visual-quality result.

## Manifest

- `media/MANIFEST.sha256` — lowercase SHA-256 for all 8 `.ts` files; verified after generation.
- `media/manifest.json` — per-file duration, measured bitrate, codec, dimensions, SAR/DAR,
  field order, fps, pix_fmt and SHA-256.
- `media/hdr-metadata.txt` — HDR/SDR color metadata from ffprobe.

## Limits

- Synthetic chart, static (no temporal motion); measured bitrate is intentionally low and is not
  a stress-test bitrate. Use a motion/segment fixture for throughput/thermal tests.
- No player, UI, provider, VPS or network was used; no visual quality, HDR rendering or device
  capability is claimed.
- The 480p/576p clips are storage 720×480/720×576 with non-square SAR; players must honor SAR
  (DAR 4:3). The 1080i clip is top-field-first (`field_order=tt`).
