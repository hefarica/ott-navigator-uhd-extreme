# t178 — UhdReceipt v2 SIDEBAND 4K: N_D (observed tunnel, incomplete receipt)

Date: 2026-12-12 21:58–22:15 America/Bogota · MiTV-AFMU1 · **no provider/VPS/commit**.

## Result

The t170 SIDEBAND observation is preserved in a real **UhdReceipt v2** plus an observation
sidecar. The receipt is **N_D**, requested PASS; it is **not** a PASS. The tunnel/SIDEBAND facts
are present, but the receipt cannot be completed without inventing values:

`receipt-v2-sideband-n_d.json` (validated by `UhdReceipt.parse`):

- `presentation_path=TUNNEL`, `tunnel_engaged=true`, `hwc_composition_type=SIDEBAND`;
- `presented_size=[3840,2160]`, `canvas=[3840,2160]`, `canvas_limited=false`;
- `drops=0` (t170 UHDSTATS PLAYING measured);
- `distance_required_m=2.5` derived from 2160;
- missing: `active_region`, `pts_us`, `cost_ms_p50/p95`, measured distance, `GL_READBACK`
  reconstruction/artifact, and a complete APK identity;
- requested PASS → `effective_state=N_D`; `accreditsPresentation=false`.

## t170 facts recorded

- Tunnel actually engaged: `UHDTUNNEL hook=true selectorTunneling=true`; codecs
  `c2.amlogic.avc.decoder`/`c2.amlogic.hevc.decoder` tunneled=true; policy
  `path=TUNNEL … canvas=3840x2160`.
- SurfaceFlinger: video layer **composition type SIDEBAND (5)**, non-null sideband stream,
  **transform IDENTITY** (`geomLayerTransform ROT_0 IDENTITY`, HWC `Transform 0`), logical bounds
  1920×1080, HWC `Disp Frame 0 0 3840 2160`, source crop -1.
- Display: active mode 3840×2160@59.94; Meson HWC `2160p60hz, deepcolor 420,10bit`, HDMI-A
  HW-Comp.
- Audio/video: `Mediahal_VideoTunnelRenderer [syncWithAudio]`, audio `sync_mode:tunnel`,
  `Tunnelrender(12)`; UHDSTATS PLAYING, droppedFrames=0, RSS 100–101 MB.
- No 0.5 transform on the SIDEBAND layer; that was the t155 non-tunnel path. No HDR claim (source
  SDR).

## Fresh verification

Attempted again on the Xiaomi: `adb connect 192.168.1.2:5555` **timed out 15 s**; `adb devices`
shows `192.168.1.2:5555 offline`. Therefore no fresh `dumpsys SurfaceFlinger`/`media` dump could
be captured. The receipt is N_D partly because the fresh verification is unavailable, not because
the t170 tunnel facts are doubted.

A **1080p SDR** fixture with continuous 440 Hz tone audio (captain guidance) was prepared:

- `fixture-1080p-sdr-tone.ts`, 31,941,576 B,
  SHA-256 `FB3097815F980D13D750868BB015FDCB914C3692019E0D7213BADE8C44F3D873`;
- H.264 1920×1080 25 fps, AAC 48 kHz mono tone, 30 s.
- It was **not used**: the device went offline before playback. No provider/network VPS.

## APK identity

- t170 debug candidate: 12,801,582 B, sha prefix `327b3c9d…32b71` (truncated in the t170
  source; not a valid 64-hex identity).
- t170 signed release: 2,571,546 B, sha
  `ce414185c97ed8baa8b2a574350a9aaceeac10077f46d31f23fdf323e995db30`, signed v1/v2.
- Preflight installed release: 2,573,779 B, sha
  `7d04f26e04269731502446d5018aa2f74ac3d006aeb5f3c81473d0254674d24d`, not debuggable.

The complete APK identity for the **device run** is therefore not established; the receipt leaves
`apk` null and lists `apk` missing rather than binding the wrong artifact.

## Validation

Added `T178SidebandReceiptTest.kt` under the receipt test source. It parses the receipt with the
strict `UhdReceipt.parse`, asserts `effective_state=N_D`, `requested_state=PASS`, SIDEBAND/TUNNEL,
3840×2160/canvas, drops=0, distance 2.5, missing fields and no accreditation. Full app unit test:

`:app:testBaseDebugUnitTest` — **326 tests, 0 failures/errors, 50 suites**, exit 0
(`gradle-test.log`).

## Limits

- N_D, not PASS. No 4K accreditation, no HDR/quality claim.
- No fresh device dump; t170 evidence is the source for the observed facts.
- No `active_region`, numeric PTS, cost, or measured distance; no synthetic values.
- No provider/VPS; no commit. The fixture is local and was not played.

## Evidence

`receipt-v2-sideband-n_d.json`, `observations.json`, `REPORT.md`,
`T178SidebandReceiptTest.kt` (test source), and the t170 team-state evidence referenced above.
