# Lua module (sandbox, permissions, watchdog)

Status: `:module:lua` implemented and unit-tested (38 tests). **The real Lua host is
UNAVAILABLE on this host**: there is no `libmpv.so`, Lua is embedded in mpv, so no script can
actually execute. Everything below is verified against a fake bridge and pure-Kotlin policy
tests; **no runtime Lua claim is made**. Device execution is BLOCKED (no ADB target).

Companion document: [`NATIVE_ENGINE.md`](NATIVE_ENGINE.md) (why mpv does not link, and the exact
resume recipe).

## Why the engine is unavailable

`mpv 0.38.0` compiles but fails to link (undefined `ra_is_gl` / `eglGetCurrentContext` / …)
because libplacebo was built `-Dopengl=disabled`; see `NATIVE_ENGINE.md` §2. Lua is embedded in
mpv, so without `libmpv.so` there is no Lua interpreter to host scripts. The module therefore:

- defines the bridge seam `LuaBridge` and ships `UnavailableMpvBridge`, whose availability reason
  names `libmpv.so` and points at `docs/NATIVE_ENGINE.md` section 2 (failure) and section 3
  (resume recipe);
- reports the real engine through the shared `Module` contract as **UNAVAILABLE/BLOCKED**, never
  as supported;
- contains **no JNI** and no `System.loadLibrary`/`external fun` (asserted by `LuaPurityTest`), so
  nothing is written against a library that does not exist.

Resume path (one line): rebuild libplacebo with its OpenGL backend, build mpv with default
gl/egl (mpv-android recipe), implement `LuaBridge` in `:player:mpv`, then rebuild the app
(`NATIVE_ENGINE.md` §3 has the full commands and the Windows traps).

## Manifest: `scripts/index.json`

The host only ever loads a script listed in the manifest, and only when its bytes match the
recorded SHA-256. Schema:

```json
{
  "schema": 1,
  "scripts": [
    {
      "id": "safe",
      "file": "safe.lua",
      "sha256": "<64 lowercase hex characters>",
      "permissions": { "network": false, "disk": false }
    }
  ]
}
```

Validation fails closed (`LuaManifest`): a missing/blank `id` or `file`, an absolute path or one
containing `..`/`\`, a non-hex/short hash, a duplicate id or malformed JSON refuses the whole
manifest. A script that is listed but missing, or whose bytes do not hash to the manifest value,
is rejected and logged *before* the bridge is called.

`permissions` defaults both flags to `false`; a script gets nothing it did not declare.

## Sandbox prelude

Before the user script, the host composes a generated prelude (`LuaSandbox`) that:

1. sets `io`, `os`, `require`, `dofile`, `loadfile`, `loadstring`, `package`, `debug` to `nil`;
2. reads the declared permissions;
3. installs the command wall table generated from `CommandPolicy.rules` (the same Kotlin table
   the tests exercise, so the Lua guard and the Kotlin policy cannot drift);
4. wraps `mp.command` and `mp.command_native`: a privileged command without the declared
   permission returns an error string instead of running; every other command passes through.

| Command | Needs `network` | Needs `disk` |
|---|---|---|
| `loadfile` / `loadlist` with a URL (`://`) | yes | – |
| `loadfile` / `loadlist` with a local path | – | yes |
| `http` | yes | – |
| `subprocess`, `run` | – | yes |
| `screenshot-to-file`, `dump-cache`, `write-watch-later-config` | – | yes |
| any other mpv command | – | – (passes) |

**Static scan first.** `ScriptScanner` rejects, before load and regardless of permissions,
scripts referencing `io.`/`io:`, `os.`/`os:`, `require(`, `dofile(`, `loadfile(`, `loadstring(`,
`debug.`/`debug:` or `package.`/`package:`. A script written for an unconfined host is refused
even if the prelude would have stubbed the global; a false positive is safer than a silent gap.
The fixture scripts `io_open.lua`, `os_execute.lua`, `dofile_use.lua`, `require_use.lua` and
`loadfile_use.lua` are all rejected by this scan.

## Timeout semantics (cooperative, not preemptive)

`LuaWatchdog` measures each script callback around the event wrapper against
`Mechanics.Lua.callback_budget_ms` = **250 ms** and returns `Ok` or `Violated`. When a violation
is detected the host unloads the script, logs the violation, sets the script state to
`VIOLATED`, and keeps the player alive; `reload(id)` can restore the script afterwards.

**Limitation, stated plainly:** Lua cannot be preemptively aborted from the host. A callback
stuck in an infinite loop cannot be interrupted (mpv's Lua has no debug hook exposed to us, and
the sandbox prelude runs inside the same interpreter). Enforcement is therefore *unload on
return* + whitelist + hash + static scan + permission wall — a runaway callback still consumes
its time slice, but the script is removed as soon as control returns and the player is not
crashed. `timeout_loop.lua` is the fixture that represents this case; the long-running test uses
a real `Thread.sleep(350)` to prove the unload/reload path (the JVM test measures the same
wrapper).

## Host API

```kotlin
val host = LuaScriptHost(
    repository = DirectoryScriptRepository(scriptsDir),  // app-private dir with index.json
    bridge = UnavailableMpvBridge,                        // real host: unavailable here
    watchdog = LuaWatchdog(),                             // budget from Mechanics.Lua
    log = { line -> Log.i("LuaHost", line) },
)
host.load("safe")            // Loaded / Rejected(reason) / Unavailable(reason)
host.unload("safe")          // UNLOADED, no-op when not loaded
host.reload("safe")          // unload + load
host.runGuarded("safe") { mpvCallback() }  // Ok / NotLoaded / Violation (unload + log)
host.statuses()              // DISCOVERED / LOADED / UNLOADED / REJECTED / VIOLATED + reason
```

`LuaModule` wraps a `LuaEngine` (the host, or `UnavailableLuaEngine` by default) and implements
the shared `Module` contract: `ModuleId.LUA`, idempotent `start`/`stop`, availability with the
reason. The registry (t17) therefore never starts Lua when unavailable. The module is pure
Kotlin with no Android/JNI imports, so it can ship in the base flavor without leaking an engine;
in the base flavor the host reports "libmpv is full-flavor only", and in the full flavor it
reports the real `libmpv.so` reason until the bridge lands.

## Tests

`:module:lua:testDebugUnitTest` (38 tests, 6 classes, local fixtures only, no network):

- `LuaManifestTest` (6) — schema, permissions, duplicate/unsafe/hash/malformed refusals.
- `LuaScriptHostTest` (11) — safe load with prelude, malicious fixtures rejected pre-bridge,
  missing file, unknown id, tampered hash, bridge refusal, unavailable bridge reason, unload/
  reload states, bad manifest, manifest reload, guarded-callback NotLoaded.
- `LuaSandboxTest` (6) — static-scan rule coverage, network/disk granted+denied, prelude
  generation and permission reflection, compose order.
- `LuaWatchdogTest` (6) — budget from Mechanics, under/over with injectable clock, real
  long-running unload+log, reload after violation, in-budget stays loaded.
- `LuaModuleContractTest` (6) — shared contract template, idempotent start/stop, unavailable
  engine, real libmpv reason, base-flavor gating, full-flavor unavailable bridge.
- `LuaPurityTest` (3) — no Android/JNI/mpv-player import, reason names libmpv + resume doc,
  removed-global list.

The tests never execute Lua (there is no Lua VM on the host and the real bridge is absent); they
verify the manifest, the generated prelude text, the Kotlin policy and the host state machine.
That is the provable part on this host; **no device script-execution claim is made**.

## Files

`app/port/module/lua/src/main/kotlin/.../module/lua/`: `JsonMini`, `LuaManifest`,
`ScriptRepository`, `LuaBridge` (+`UnavailableMpvBridge`), `ScriptScanner`, `CommandPolicy`,
`LuaSandbox`, `LuaWatchdog`, `LuaScriptHost`, `LuaModule`. Test fixtures:
`app/port/module/lua/src/test/resources/lua/scripts/` (index.json + 11 scripts). Documentation:
this file; `NATIVE_ENGINE.md` for the resume recipe.
