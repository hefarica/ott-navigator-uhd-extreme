# t142 — Xiaomi GLES on-device verification: BLOCKED

Date: 2026-12-12 14:08–14:10 America/Bogota · `192.168.1.2:5555` · `MiTV-AFMU1`
(Android 14/API34, `armeabi-v7a`, GLES version `196610` = 3.2). **No PASS.**

## Why BLOCKED

The authorized APK is installed and the device is reachable, but **the authorized release APK
cannot be driven through the fixture**:

1. **Authorized APK is non-debuggable.** `app-base-arm64-v8a-release.apk` =
   `281606A149391BE80405F778E8BAAF597ED270B8B3C120A888404FA54B47B389`, 2,565,196 B,
   signed v1/v2 (cert `e1885ea2…c4029`). `dumpsys` flags after install:
   `[ HAS_CODE ALLOW_CLEAR_USER_DATA ]` — **no DEBUGGABLE**. The app's fixture/test hooks are
   gated by `AppGraph.isDebuggable` (`MainActivity.kt:350-352`), so the extra
   `uhdextreme.test.url` is ignored by this APK.
2. **The UI "Emisión en directo" action does not start our player/fixture.** Tapping
   `uhd_home_live` (816,495) launched the external package
   `appnovatica.tv/studio.scillarium.ottnavigator.PlayerActivity` instead of our
   `com.hfrc.ottnavigator.uhdextreme` player. I immediately ran `am force-stop appnovatica.tv`
   and returned to the launcher; no provider credentials were entered and no data was cleared.
   No `UHDGLES`/`UHDSTATS` line from our package was observed.
3. **No measurement is possible with the authorized artifact**: no GLES support verdict, no
   ACTIVE/HOLD_NATIVE chain status, no FPS/error counters. Therefore I cannot claim the t141
   result independently for this APK.

## What was done (device hygiene)

- Device confirmed online: `MiTV-AFMU1`, API 34, `armeabi-v7a`, Amlogic, GLES 3.2.
- Old installed candidate was the **debug** build `0C08FECC…2B1B` (debuggable, t141-era).
  It was uninstalled to resolve the signature conflict, then **only** the authorized release
  `281606A1…B389` was installed on this device. No other device received it.
- Installed package hash verified on-device: `281606a1…b389`.
- `studio.scillarium.ottnavigator` is not installed on this Xiaomi (`pm list packages` has no
  match); it was not touched. Canary/APE packages were not modified; the external
  `appnovatica.tv` that was unintentionally opened was force-stopped only.
- Local fixture **is available** on the host at `http://192.168.1.3:18080` (health OK,
  30 segments); it was not used for playback because the authorized APK has no working trigger.
  No VPS/provider/credentials.

## Evidence

`docs/devices/xiaomi-real/t142-gles/`:
- `initial.xml` — Home UI at 1280×900-ish physical/override? XML hash
  `B32A075C7ED058604523172A280EE13483149232BB77EF85A73A6C96AD7E4913`, 16,582 B.
- `initial.png` — SHA-256 `26F76F44813642D911381A28A4FBFDB46E33216A4D57ACC71ECAE687FF667155`,
  98,105 B.
- `install.txt` — install/uninstall, package hashes, launch log.
- `BLOCKED.md` — this report.

## Unblock options (Lead decision)

1. Authorize a **debuggable** APK hash (the existing debug build is `0C08FECC…2B1B`) for t142;
   its test hooks can drive the local fixture; or
2. Provide a **release-safe fixture/URL trigger** in the authorized release APK; or
3. Explicitly authorize the external-player path and provide the local fixture URL it should
   open — but that must not use a provider/VPS or credentials.

Then rerun: install authorized build on MiTV-AFMU1 only, start the local fixture, trigger
playback, capture `UHDGLES` supported/chain/ACTIVE-or-HOLD_NATIVE and `UHDSTATS` FPS/dropped/
errors for a measured interval, and report PASS only with those logs.

**No PASS; no effect/default claims; REA-0 remains OPEN.**
