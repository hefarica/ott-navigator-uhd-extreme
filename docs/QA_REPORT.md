# QA report - phase 1

## What was actually run

| Check | Command | Result |
|---|---|---|
| Mechanics contract compiles | `port\scripts\verify_golden.cmd` | `COMPILED_OK` (Kotlin 2.1.20) |
| Golden suite | same script, JUnit 4.13.2 | **`OK (63 tests)`**, 25 further tests ignored |
| Value count | `python tools\gen_port_mechanics.py` | `values=83 sourced=58 unconfirmed=25 declarations=85` |
| Desktop prototype still runs | `python main.py --screenshot shots/*.png` | exit 0, five screens, all non-blank |

63 executed + 25 ignored = 88 tests: one per value (83), the contract-shape test, the cache
split test, and three architecture guards.

## What was not run, and why

`./gradlew assembleRelease` **was not run and no APK was produced.** The reason is the
machine, not the code:

- **No Android SDK.** `C:\Android` holds only `platform-tools`. There is no `platforms/`,
  no `build-tools/`, no `sdkmanager`, and `ANDROID_HOME`
  (`C:\Users\HFRC\AppData\Local\Android\Sdk`) does not exist.
- **No Gradle**, and so no `gradlew` wrapper. The wrapper is a binary that `gradle wrapper`
  writes; it cannot be invented by hand.
- A JDK is present (OpenJDK 17.0.10), and the network is open, so installing the SDK and
  Gradle is possible - but it is a multi-gigabyte install *outside* this project folder, so
  it needs the person's approval, and it was not attempted.

Consequently phases 2 to 8 (network, player, MAXQ, image, mpv, UI, hardening) and the 13
modules they describe are not written. Writing them without a compiler to check them would
be untested code presented as working.

## Next steps, in order

1. Install the Android SDK (platform 36, build-tools 36) and Gradle 8.11, then
   `gradle wrapper --gradle-version 8.11.1` in `port/`.
2. Add `:app` as a Compose-for-TV module and confirm `assembleDebug` runs.
3. Then the phase order in the brief, committing per phase.
