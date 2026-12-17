# Remux export (`UhdRemuxWindow`) — hardened passthrough

Scope: `app/port/app/src/main/kotlin/com/hfrc/ottnavigator/uhdextreme/uhd/remux/`.
This is an **export** path. It is never the playback path (`RemuxUsage.NOT_THE_PLAYBACK_PATH`).

## The one rule

> A remux copies the video bitstream. It does not re-encode it, and it never changes resolution.
> The upscale ladder (CAS/RCAS, panel scaling) is a **playback-time** concern.
> `RemuxUsage.RESOLUTION_NOTE` states exactly this and travels in every plan.

## 1. There is no Effects parameter

`TransformerConfig` has a **private constructor** and a single factory, `TransformerConfig.create(...)`.
The factory takes `requestedEffects: List<String> = emptyList()` and runs `assertNoEffects`, which
throws `IllegalArgumentException` naming the API limitation when anyone tries to attach an effect:

```
the remux Transformer has no Effects parameter; got requestedEffects=[cas]
```

`hasEffects` is a constant `false`, so no caller can construct — or even represent — an effect chain.
`media3-transformer` is not a dependency of `:app` (declaring it is outside this task's scope), so the
deliverable is the plan plus the exact `TransformerConfig` the wiring must apply.

## 2. Container × codec matrix (`RemuxMatrix`)

Output container is always **fMP4**. Every cell explains itself.

| Codec | fMP4 | Condition |
|---|---|---|
| H.264 / AVC | ✅ copy | — |
| HEVC | ✅ copy | — |
| AV1 | ⚠️ only if declared | requires `av1InFmp4Supported` from the platform/muxer probe |
| VP9 | ❌ rejected | `CODEC_NOT_SUPPORTED_IN_CONTAINER`, no silent transcode |

Sources accepted: TS, fMP4, MKV, AVI — all remux to fMP4 when the codec is allowed.

## 3. Audio cannot drag video with it

The plan carries the video **fingerprint** of the source and of the output
(`VideoFingerprint(mime, width, height, codecConfigHash)`). `ReadyPlan` refuses to exist unless
`videoFingerprint == sourceFingerprint`, so an audio-only transcode provably leaves the video
bitstream untouched. Video re-encoding is refused outright (`VIDEO_TRANSCODE_FORBIDDEN`), therefore
*"audio transcode + video re-encode"* can never be promised: `DeclaredTranscode(video = true)` is
rejected even when the audio side is declared.

## 4. Size and window

| Situation | Result |
|---|---|
| window ≤ 0 | `WINDOW_INVALID` |
| window > 600 s | `WINDOW_TOO_LONG` (refused, never truncated) |
| default | **120 s** |
| budget | **2 GiB binding** refused above; **8 GiB hard** refused above |
| bitrate unknown / `availableBytes` unknown | **only the 120 s default is allowed**; 600 s is refused with `SIZE_UNKNOWN` |
| estimate > usable space | window **reduced** to what fits, with a note |
| usable space ≤ 0 | `DISK_SPACE_INSUFFICIENT` |
| not even 1 s fits | `DISK_SPACE_INSUFFICIENT` |

### Free space

`availableBytes` is `StatFs.getAvailableBytes()` measured by the caller at request time. The planner
subtracts `RemuxLimits.DISK_HEADROOM_BYTES` (**500 MB**) that must stay untouched, records
`ReadyPlan.freeBytesAtStart` for the log, and either reduces the window or refuses. It never
overwrites free space and never guesses.

## 5. Audio policy

- passthrough: `audio/mp4a-latm`, `audio/mpeg`, `audio/opus`, `audio/vorbis`, `audio/flac` → `Copy`
- `audio/ac3`, `audio/eac3` → `TranscodeToAac` **only** with `DeclaredTranscode(audioAc3ToAac = true)`,
  otherwise `AUDIO_TRANSCODE_NOT_DECLARED` (never silent)
- no audio → `NoAudio`; anything else → `AUDIO_MIME_NOT_SUPPORTED`

## 6. Encoder documentation (no 4K claim)

Every plan documents the declared encoder (`Declared(maxWidth,maxHeight).reachesUhd` or
`NotDeclared(reason)`). A remux needs no encoder, so a 4K source keeps its resolution through the
copy — but **no encoded 4K file is promised**, because video re-encoding is refused by design.

## 7. Tests

`app/port/app/src/test/kotlin/.../uhd/remux/UhdRemuxWindowTest.kt` — **31 tests**, covering the
matrix, the private constructor + factory assertion, fingerprint passthrough under audio transcode,
the `SIZE_UNKNOWN` 120 s rule, the 500 MB headroom arithmetic (including the reduced-window path and
both refusal paths), the 2 GiB/8 GiB budgets and the resolution note.

```
pwsh -NoProfile -File app/port/scripts/gradle_locked.ps1 -Tasks ":app:testBaseDebugUnitTest" -ExtraArguments "--console=plain"
```

No UI, no settings, no provider, no commit.