# t155 — Xiaomi 4K video-axis measurement (debug 0C08): mixed 4K decode / 1080 app composition

Date: 2026-12-12 16:06–16:09 America/Bogota · `MiTV-AFMU1` (`192.168.1.2:5555`) ·
authorized debug APK **0C08** (`0c08fecc22b6b69dcab30dd56597d91d219dd1282ec76a441917660bdbf82b1b`).
No provider/network/VPS; studio/Canary/APE untouched.

## Fixture

- Local H.264 MPEG-TS **3840×2160**, 25 fps, 30 s, **44,996,484 B**, SHA-256
  **C00F567690AF125FDD324D911682F80D502310DEBF45394C0069987EA80D2EC7**.
- Served on host `127.0.0.1:18082`, exposed with `adb reverse tcp:18082 tcp:18082`; no VPS/provider.
- Launch: `am start -W … -e uhdextreme.test.url http://127.0.0.1:18082/fixture-4k.ts`; foreground
  `com.hfrc.ottnavigator.uhdextreme` (not appnovatica).

## Display / panel

- `mActiveModeId=23` → **3840×2160@59.94** (`2160p60hz`); `mBaseDisplayInfo real 3840×2160`.
- HDMI output reported `2160p60hz`; SystemControl logs `axis is 3840x2160`,
  `MapDbTvoutWithIOResolution inputFrameHeight 2160 outputFrameHeight 2160`.
- **App display override remained 1920×1080** (`wm size`: Physical 3840×2160, Override
  1920×1080; density 320). `wm size reset` did not clear the TV override.
- `screencap` is **1920×1080**.

## Decoder / video plane

- `mali_gralloc am_gralloc_get_uvm_decoder_para: w*h(3840*2176)` (alignment row).
- `C2Vdec` active; `SurfaceTexture`/`SurfaceView` buffers **w/h 3840×2160**, 12,240 KiB each.
- `UHDSTATS`: `playerState=PLAYING`, `droppedFrames=0`, `rssMb=108–111`,
  `codecMime=video/avc`.
- `UHDGLES`: support `supported=true coherent=false` (TWO_GB/1080); then
  `ACTIVE chain=tier-1080p effects=2` (CAS/RCAS, no SR). No visual/quality claim.

## SurfaceFlinger / composition

From `dumpsys SurfaceFlinger`:
- Video layer `SurfaceView[…](BLAST)#401`:
  `geomBufferSize=[0 0 3840 2160]`, `geomContentCrop=[0 0 3840 2160]`,
  layer transform **SCALE 0.5**, `geomLayerBounds=[0 0 3840 2160]`,
  `composition type=DEVICE`, `displayFrame=[0 0 3840 2160]`,
  `sourceCrop=[0 0 3840 2160]`, dataspace BT2020_ITU.
- Layer-space visible region is **1920×1080**; output visible region is **3840×2160**.
- The app UI layer is `geomBufferSize=[0 0 1920 1080]`; screenshot is 1920×1080.

**Interpretation:** the **decoder and video buffers are real 4K**, the **panel/HDMI mode is 4K**,
but the **app/UI composition is 1080p** (override + 0.5 layer transform) and the 4K scanout is
reached with HWC scaling. This is **not a 4K UI**; a 4K video plane is present, but the
composition surface is 1080. No claim of full 4K composition or visual quality is made.

## Verdict

**Mixed / no 4K-UI claim:** HDMI/panel 4K and 4K decode are measured; app UI/screenshot and the
SurfaceView layer-space composition are 1920×1080 with an explicit 0.5 scale. The task’s
“decoder 4K but composition 1080” condition is therefore **confirmed as an explicit downscale**;
4K-only UI is not claimed. HDR/quality unmeasured.

## Evidence

`docs/devices/xiaomi-real/t155-4k/`: `display-fixture.txt` (`7A416376…FB24`),
`codec-lines.txt` (`711A11A3…F383`), `sf-layers-context.txt` (`945F1E1D…8455`),
`screenshot.png` 1920×1080 (`85469C6A…93F5`), `ui-initial.xml`
(`13EBC8D3…D3E0`), `ui-player.xml` (`8B918750…FE56`), `logcat-4k.txt`.

Cleanup: app stopped, `adb reverse tcp:18082` removed, local HTTP server stopped, fixture deleted,
Xiaomi restored to 1920×1080@320 and launcher; no commit.
