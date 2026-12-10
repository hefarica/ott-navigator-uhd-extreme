# Android port - phase 1 (mechanics contract)

The desktop prototype it comes from is one folder up (`app/main.py`, Python + tkinter). This
folder is the start of the native port: Kotlin, later Compose for TV and Media3.

## Compatibility documentation

- [docs/DEVICE_QUIRKS.md](docs/DEVICE_QUIRKS.md) — every quirk: applies-when predicate
  (model + probe fact), corrections, static tests, and the BLOCKED device verdict.
- [docs/COMPATIBILITY.md](docs/COMPATIBILITY.md) — settings ↔ capability ↔ probe ↔ UI
  matrix (disabled rows carry a visible reason; no device PASS claimed).
- [docs/devices/README.md](docs/devices/README.md) — target matrix, current execution
  status, per-target evidence index and the exact commands to reproduce.
- [docs/ACCEPTANCE.md](docs/ACCEPTANCE.md) — interim acceptance matrix: static/build gates
  PASS, every device criterion BLOCKED with its resume command.
- [docs/VERIFICATION_T39.md](docs/VERIFICATION_T39.md) — round-2 verification: 53/0 app
  gate, APK/manifest evidence, temporal hash warning, three device criteria BLOCKED.

## What is here

```
settings.gradle.kts, build.gradle.kts, gradle.properties   Gradle scaffold
core/mechanics/
  src/main/kotlin/.../mechanics/Mechanics.kt               GENERATED: every value, one home
  src/test/kotlin/.../mechanics/MechanicsGoldenTest.kt     GENERATED: one test per value
  src/test/kotlin/.../mechanics/ArchitectureTest.kt        no number repeated outside Mechanics
docs/PORT_MAP.md                                           value -> constant -> test -> evidence
docs/QA_REPORT.md                                          what was run and what was not
scripts/verify_golden.cmd                                  compile + run the suite without Gradle
scripts/build_all.sh                                       the release build, for a machine with an SDK
```

`Mechanics.kt`, `MechanicsGoldenTest.kt` and `docs/PORT_MAP.md` are **generated** from
`app/mechanics.json` by `app/tools/gen_port_mechanics.py`. Edit the JSON, re-run the
generator; never hand-edit them, or the two drift apart.

## Running the suite without an Android SDK

```
port\scripts\verify_golden.cmd
```

That uses the Kotlin compiler and JUnit jars kept in `port/.tools`. Current result:
`COMPILED_OK` then `OK (63 tests)` with 25 ignored.

## Running it properly

Needs a JDK 17 plus the Android SDK and Gradle:

```
gradle wrapper --gradle-version 8.11.1     # once, writes gradlew
./gradlew testDebugUnitTest
./gradlew assembleRelease
```

`assembleRelease` cannot succeed yet: this machine has no Android SDK and no Gradle, and the
`:app` module does not exist. See `docs/QA_REPORT.md`.
