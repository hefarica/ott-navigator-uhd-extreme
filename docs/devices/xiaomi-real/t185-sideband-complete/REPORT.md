# t185 — SIDEBAND receipt completion: N_D (GL_READBACK impossible for tunnel)

Date: 2026-12-12 22:38–22:50 America/Bogota · MiTV-AFMU1 · **no provider/VPS/commit**.

## Result

The live tunnel was exercised end-to-end on the Xiaomi with the captain-guided **1080p SDR +
continuous 440 Hz tone** fixture. The receipt is **N_D**, requested PASS; it is not PASS.
Everything observable was measured; the missing PASS fields are the ones a SIDEBAND tunnel
cannot produce without inventing them:

`receipt-v2-sideband-live-n_d.json` (strict `UhdReceipt.parse` validated):

- `presentation_path=TUNNEL`, `tunnel_engaged=true`, `hwc_composition_type=SIDEBAND`;
- `presented_size=[1920,1080]`, `canvas=[1920,1080]`, `canvas_limited=false`,
  `active_region=[0,0,1920,1080]` (SurfaceView layer bounds);
- **numeric PTS**: `pts_us=90000007` derived from the live log
  `now audio pts 90000005279 vpts 90000007200` (raw vpts in ns; conversion /1000);
- `drops=0`, player **PLAYING**, RSS 126–132 MB;
- APK identity: `a7952b69…f4c9`, 12,801,714 B, flavor `base`, ABI `armeabi-v7a`,
  debug-signed (`CN=Android Debug`), debug build; on-device hash matches;
- missing: `chain_hash`, `reconstruction_method`, `artifact_width/height/hash`,
  `distance_measured_m` → effective **N_D**.

## Live tunnel evidence

- `UHDTUNNEL`: `hook=true selectorTunneling=true`; codecs `c2.amlogic.avc.decoder` and
  `c2.amlogic.hevc.decoder` tunneled=true.
- `UHDTUNNEL policy path=TUNNEL hook=true presented=1920x1080 hdr=false requestTunneling=true
  glDisabled=true routeCause=- canvas=1920x1080 canvasLimited=false`.
- `UHDGLES HOLD_NATIVE reason=TUNNEL active: GL chain disabled by exclusivity (presented=1920x1080)`.
- Audio/video: `Mediahal_VideoTunnelRenderer [syncWithAudio] audio have started`;
  `audio_hw_hal_stream sync_mode:tunnel`; `Tunnelrender(12)`; `UHDSTATS PLAYING droppedFrames=0`.
- SurfaceFlinger layer `SurfaceView[…](BLAST)#147`: **composition type=SIDEBAND (5)**,
  **sideband stream=0xf4ad3050**, **geomLayerTransform (ROT_0) (IDENTITY)**,
  `geomLayerBounds=[0 0 1920 1080]`; the app/UI layer is 1920×1080.
- Display: `mActiveModeId=3`, physical 3840×2160 @ **59.94006 Hz**, physicalFrame 3840×2160,
  logicalFrame 1920×1080; no 4K UI claim.
- PTS: `now audio pts 90000005279 vpts 90000007200`; `apts=0x14f46b1a62`;
  `set start pts64: 90000005280`. Raw values are in `observations-live.json`.

## Why no GL_READBACK / PASS

A SIDEBAND tunnel is composited by HWC and the GL chain is explicitly disabled
(`HOLD_NATIVE`). There is **no GL framebuffer to read back**. A screenshot (`screenshot-player.png`,
1920×1080, SHA `C86CBCD1…8689`) is a display capture, **not** a `GL_READBACK` artifact and was
not labelled as one. Therefore `reconstruction_method`, artifact dimensions/hash and chain hash
cannot be supplied honestly; the receipt is N_D. This is a structural limitation of the tunnel
path, not a missing API.

No physical viewing distance was measured; required distance for presented 1080 is **2.0 m**,
so `distance_measured_m` is also absent → N_D. No cost p50/p95 measurement is fabricated.

## Cleanup

`uhd_tunneling` deleted, `adb reverse tcp:18082` removed, local HTTP server stopped, app
force-stopped, display restored 1920×1080@320, launcher focused. Debug APK remains installed for
the lab; no provider/VPS/commit.

## Tests

`T185SidebandLiveReceiptTest` parses the receipt with strict `UhdReceipt.parse` and asserts
N_D/requested PASS, TUNNEL/SIDEBAND/tunnel_engaged, 1920×1080/canvas/active region, PTS,
drops, APK identity and missing GL_READBACK fields. Full app unit suite: **332 tests, 0 failures/errors (51 suites)**, exit 0.

## Evidence

`receipt-v2-sideband-live-n_d.json`, `observations-live.json`, `screenshot-player.png`,
`surfaceflinger-live.txt`, `display-live.txt`, `logcat-live.txt`, `logcat-play2.txt`,
`sf-sideband-context.txt`, `install.txt`, `run-2.txt`, `gradle-test.log`.

