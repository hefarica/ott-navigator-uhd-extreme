# t195 — Memory budget from device sources + paired RSS/PSS (720p source, 4K canvas)

Date: 2026-12-13 00:08–00:18 America/Bogota · MiTV-AFMU1 · **no provider/VPS/commit**.
No visual/4K-content claim: the source fixture is 720p; 3840×2160 is the GL canvas target.

## Device memory budget (no 350 MB fallback)

`scripts/device/memory-budget.ps1` reads real device sources:

| source | observed |
|---|---|
| `dalvik.vm.heapgrowthlimit` | **256 MB** |
| `dalvik.vm.heapsize` | 384 MB |
| `/proc/meminfo` MemTotal | 1,917 MiB (1,963,544 kB) |
| `/proc/meminfo` MemAvailable at probe | 544 MiB |
| `/proc/meminfo` MemFree at probe | 114 MiB |
| lowmemorykiller `minfree`/`adj` | **N/D** — `/sys/module/lowmemorykiller/parameters` absent on this build |

**Budget = min(heapgrowthlimit, MemAvailable) = min(256, 544) = 256 MiB**,
source `min(dalvik.vm.heapgrowthlimit=256MB, MemAvailable=544MB)`
(`memory-budget.json`). If both sources are unreadable the script returns N/D; there is no 350
fallback. Self-test 5/5 (`memory-budget-selftest.txt`).

## What changed

- **New** `app/port/scripts/device/memory-budget.ps1`: device facts + pure budget function +
  `-SelfTest` + JSON output.
- **`soak.ps1`**: `-MaxPssMb` default is now **0 = derive from device**; explicit positive values
  remain an explicit override; gate and `summary.json` record `memoryBudgetMb`,
  `memoryBudgetSource`, heap/total/available/LMK. The old 350 default is gone.
- **`app/mechanics.json`**: removed the unsourced `rss_ceiling_mb: 350` entry; regenerated
  `Mechanics.kt`, `MechanicsGoldenTest.kt`, `ArchitectureTest.kt`, `docs/PORT_MAP.md`
  (`values=183 sourced=157 unconfirmed=26 declarations=185`). No generated test or literal 350
  remains; historical device docs are untouched.
- `AndroidStats` comment, `scripts/device/README.md`, `docs/ACCEPTANCE.md`,
  `docs/devices/README.md` now name the derived budget instead of a fixed 350 MB.

## Paired RSS/PSS measurement (same method, band and fixture)

Fixture: local H.264 **1280×720** 25 fps, AAC 48 kHz mono continuous 440 Hz tone, 30 s,
SHA-256 `2289DC8140A4BB2FBBCC5460710877997207147BBA4BB6B83A0354A7F8009838`.
Same app debug APK `a7952b69…f4c9` (base/armeabi-v7a), same band **P3 / 2 scale stages**, tunnel
off. Two independent runs; each sample is the **same `dumpsys meminfo` call** for
`TOTAL PSS` and `TOTAL RSS`, every 2 s, 8 samples/run:

- `UHDGLES ACTIVE chain=uhd-P3-2s ... canvas=3840x2160 active=3840x2160`
- `UHDTUNNEL policy path=GL_CHAIN hook=false presented=1920x1080 source=1280x720 canvas=3840x2160`

| run | samples | PSS mean/min/max (MB) | PSS sd | RSS mean/min/max (MB) | RSS sd | RSS−PSS mean (MB) |
|---|---:|---:|---:|---:|---:|---:|
| A | 8 | 109.56 / 107.80 / 111.61 | 1.60 | 179.87 / 178.95 / 180.11 | 0.37 | 70.30 |
| B2 | 8 | 108.04 / 106.04 / 110.42 | 1.78 | 177.43 / 176.66 / 177.59 | 0.31 | 69.39 |
| **all 16** | 16 | **108.80 / 106.04 / 111.61** | **1.82** | **178.65 / 176.66 / 180.11** | **1.30** | — |

Variance: PSS range 5.57 MB (sd 1.82); RSS range 3.45 MB (sd 1.30). Both observed PSS and RSS
are below the **256 MiB derived budget** (PSS max 111.61, RSS max 180.11 MB). The paired RSS is
consistently ~70 MB above PSS, so reporting only PSS would understate the process footprint.

## Limits

- Process PSS/RSS only; not a system-wide memory claim.
- 16 samples over two short runs, not a 2 h soak; no thermal/ANR/2 h claim.
- LMK parameters are N/D on this build; the budget uses heapgrowthlimit + MemAvailable.
- Source is 720p; canvas 3840×2160 is an upscale target. **No 4K content, quality, HDR or visual
  claim.** No provider/VPS/commit.

## Gates

- `:app:testBaseDebugUnitTest`: **377 tests, 0 failures/errors, 57 suites**, exit 0.
- `:app:assembleBaseRelease`: **BUILD SUCCESSFUL**, exit 0.
- `memory-budget.ps1 -SelfTest`: **5/5 PASS**.
- `soak.ps1` parses with 0 errors.

## Evidence

`app/port/docs/devices/xiaomi-real/t195-memory-budget/`: `memory-budget.json`,
`memory-budget-selftest.txt`, `device-memory-sources.txt`, `meminfo-A.json`, `meminfo-B2.json`,
`stats.json`, `logcat-A.txt`, `logcat-B2.txt`, `run-A.txt`, `run-B2.txt`, `gradle-test.log`,
`gradle-assemble.log`, `REPORT.md`.
