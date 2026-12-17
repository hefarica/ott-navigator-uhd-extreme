# G2-fix — cold start en el Xiaomi real (t50)

Fecha: **2026-12-11** (America/Bogota). Rama `fix/playback`. Base de código: `b562690`
(G4/Media3 1.8.1) + los cambios de esta tarea.

**Veredicto: INDETERMINADA para el objetivo de cold start.** El dispositivo está **OFFLINE**
(ping OK, puerto ADB 5555 cerrado) desde el inicio de la ventana, así que no se pudieron tomar
las 5 muestras «después». **No se reclama G2 PASS ni un cold start <2,5 s**: la única evidencia
medida sigue siendo la de G2/G2-bis (antes). Las optimizaciones están implementadas, compiladas y
probadas estáticamente; la medición en dispositivo queda pendiente con el comando exacto de §8.

## 1. Target y estado del dispositivo

Target corregido por el Lead: `MiTV-AFMU1` (normalizado `MiTV_AFMU1`), Xiaomi, Android 14/API 34,
SoC `AMLS905X5M`, ABI `armeabi-v7a`, 2 GB, serial `192.168.1.2:5555`.

Comprobaciones de esta ventana (2026-12-11, 00:46–00:52 America/Bogota):

| comprobación | resultado |
|---|---|
| `adb devices -l` | lista vacía (el transporte offline previo desapareció tras `adb kill-server`) |
| ping `192.168.1.2` | **OK** (responde a ICMP) |
| TCP `192.168.1.2:5555` | **connect=false** en 3 s |
| TCP 43201 / 5037 / 8080 | **connect=false** |
| `adb connect 192.168.1.2:5555` (3 intentos, 12 s cada uno) | **timeout**, sin salida útil |
| `adb kill-server` + reintento | daemon arrancó; dispositivo sigue ausente |

El TV está en standby o con ADB desactivado: hace falta despertarlo y volver a habilitar
Depuración ADB. No es un fallo de la app ni del host.

## 2. Antes: distribuciones medidas

Dos campañas sobre el target corregido, `am force-stop` + `am start -W`, 2 s entre arranques:

| campaña | muestras TotalTime (ms) | mediana | máximo | <2500 ms |
|---|---|---|---|---|
| G2-bis (misma app, 2026-12-10T14:26) | 4162, 3760, 4003, 3840, 3828 | **3840** | 4162 | **0/5** |
| G2 intento 1 (runtime alternativo, 14:13) | 4461, 3111, 2650, 2552, 2342 | 2650 | 4461 | 1/5 |

Evidencia: `docs/devices/xiaomi-real/g2bis-coldstart-20261210T142636.txt`,
`docs/devices/xiaomi-mitv-4k/g2-startup-20261210T141354.txt`. La última campaña es la referencia
válida del target: **mediana 3840 ms, 0/5 bajo 2,5 s**. El objetivo es mediana <2500 y máximo
≤3000; el margen a recortar era de ~1,3 s de mediana.

## 3. Instrumentación añadida

Cada fase emite una línea bajo el tag `UHDSTARTUP`:

```
phase=<nombre> t=<ms desde el origen del proceso> delta=<ms desde la marca anterior>
```

| marca | dónde |
|---|---|
| `application_oncreate` | `UhdApplication.kt` (nuevo entry point; `AndroidManifest.xml` `android:name=".UhdApplication"`) |
| `activity_oncreate_start`, `app_graph_initialize`, `set_content` | `MainActivity.kt:145-156` |
| `compose_first_frame` | `UhdApp.kt:81` (`withFrameNanos`) |
| `first_frame_posted` | `MainActivity.kt:160` (tras el primer `onDraw` real) |
| `probe_start`, `probe_resolved`, `profile_applied` | `MainActivity.kt:289,298,308` |
| `profile_store_created`, `profile_cache_loaded`, `probe_begin`, `probe_end` | `ProfileRepository.kt:58,69,71-72` (el coste del keystore y el de la sonda quedan separados) |
| `ingest_store_created` | `IngestSettingsStore.kt:58` (hilo warm, tras primer frame) |
| `ingest_warm_start/done` | `AppGraph.kt:103-121` |
| `self_check_done` | `MainActivity.kt:206` |
| `service_oncreate`, `service_connected`, `service_start_requested` | `PlaybackService.kt:52`, `MainActivity.kt:54,415` |

`StartupTrace` usa `SystemClock.elapsedRealtime()` y `AtomicLong`; es solo medición (un `Log.i`
por fase, ninguna decisión de política). El harness lo lee con
`adb logcat -d -s UHDSTARTUP` y lo cruza con el `TotalTime` de `am start -W`.

## 4. Cuellos de botella identificados (análisis estático antes/después)

Sin dispositivo no hay traza runtime; los costes se identificaron por lectura del código del
camino de arranque. Se marcan como **análisis estático**, no como milisegundos medidos.

| coste previo | evidencia «antes» (HEAD `b562690`) | cambio «después» | tipo |
|---|---|---|---|
| Creación del **perfil cifrado** en `MainActivity.onCreate` | `AppGraph.initialize` construía `ProfileRepository` (`AppGraph.kt:77`) y su constructor crea `EncryptedProfileStoreImpl`; éste ejecuta `MasterKey.Builder(...).build()` + `EncryptedSharedPreferences.create(...)` (`EncryptedProfileStoreImpl.kt:41-53`) en el hilo principal | `profileRepository` es `by lazy` (`AppGraph.kt:51`) y sólo lo toca el worker de la sonda (`MainActivity.kt:283-300`), después del primer frame | estático |
| Creación del **store cifrado de ingest** + `loadSaved()` en main | `AppGraph.kt:78-80`: `IngestSettingsStore(appContext)` (mismo patrón MasterKey/EncryptedSharedPreferences, `IngestSettingsStore.kt:36-58`) y `loadSaved()` antes de `setContent` | `ingestStore`/`ingestController` son lazy (`AppGraph.kt:56-64`); `warmIngestAsync()` los crea en un hilo daemon tras el primer frame (`AppGraph.kt:103-121`) | estático |
| **PlayerView** de Media3 inflado en la primera composición | `UhdApp.kt` (antes) creaba siempre `AndroidView { PlayerView(context) }` en `PlayerScreen` | sólo se infla cuando `surfaceReady = connected || controller != null || snapshot.active` (`UhdApp.kt:226-236`); antes de eso es un `Box` negro y el overlay existente | estático |
| **SelfCheck** (60+ invariantes) en el hilo principal | `AppGraph.applyResolved` ejecutaba `ui.selfCheck = SelfCheck.summaryIfDebug(...)` (`AppGraph.kt` antes, línea 115) | se ejecuta en hilo daemon tras el primer frame (`MainActivity.kt:197-209`) y sólo publica el resumen (`AppGraph.applySelfCheck`) | estático/CPU pura |
| **Diálogo de permiso** POST_NOTIFICATIONS en `onCreate` | `MainActivity.onCreate` llamaba `requestNotificationPermissionIfNeeded()` (antes línea 150) | se pide al arrancar el servicio de reproducción (`MainActivity.kt:414`), no al pintar la UI | estático |
| **Sonda** compitiendo con el primer frame | `startProbe()` se llamaba al final de `onCreate`; el worker de probe (enumeración de códecs/audio) arrancaba antes de que la UI estuviera dibujada | `startProbe()` se lanza en `afterFirstDrawnFrame` (`MainActivity.kt:159-169,178-195`), después del primer `onDraw` real; el `postOnAnimation` no bastaba porque puede ejecutarse antes del traversal | estático |

La app **no** tiene un `Application` pesado: el nuevo `UhdApplication.onCreate` sólo marca el
origen y no crea stores. `SettingsStore` (SharedPreferences plano) sigue en `AppGraph.initialize`
porque es barato y lo usan la UI y las mutaciones.

### Decisión sobre el perfil conservador

La sonda sigue siendo **la única fuente de verdad** para capacidades y quirks. Se muestra UI antes
de que termine, pero **no se sintetiza un perfil «conservador» no probado** para habilitar ajustes
o reproducción: hasta que la sonda resuelve, `resolved` es null y las acciones que dependen del
perfil están deshabilitadas. Si la sonda falla, `ProfileRepository` devuelve el perfil conservador
de siempre (`CompatibilityPolicy.conservativeProfile`), como antes. Esto respeta «probe first» y
evita que la reputación/quirks se calculen con hechos inventados. La sonda arranca inmediatamente
después del primer frame, así que la ventana sin perfil es corta y no bloquea el arranque visual.

### DeviceProfile cache

Ya existía `ProfileCache` sobre el blob cifrado (`ProfileRepository.resolve()`); se sigue usando
en el worker de la sonda, incluido `loadedFromCache`/`persisted`. No se añadió una caché en claro
ni se saltó la sonda: la sonda se ejecuta siempre y el blob cifrado es la copia crash-safe.

## 5. Lo que no se hizo

- **Baseline Profile / Macrobenchmark:** no se añadió. El proyecto no tiene módulo de
  macrobenchmark/plugin de baseline profiles y generarlo en este host sin dispositivo no es
  verificable; añadirlo habría cambiado Gradle y el APK sin poder medir. Queda como trabajo futuro
  cuando el dispositivo esté online.
- No se desactivó ni comentó la sonda, los quirks ni ningún gate. No se tocó G4 (datasource,
  buffer, switch queue).
- No se reclamó ninguna mejora de tiempo: sólo se eliminó trabajo del camino crítico y se movió a
  workers posteriores al primer frame.

## 6. «Después»: medición pendiente (INDETERMINADA)

No se pudieron tomar las 5 muestras después porque el dispositivo está OFFLINE (§1). Por tanto:

| run | antes (G2-bis) | después |
|---|---|---|
| 1 | 4162 ms | N/D — device offline |
| 2 | 3760 ms | N/D |
| 3 | 4003 ms | N/D |
| 4 | 3840 ms | N/D |
| 5 | 3828 ms | N/D |
| mediana | 3840 ms | **INDETERMINADA** |

**G2-fix = INDETERMINADO. No hay PASS de cold start.**

## 7. Verificación estática ejecutada

Comandos serializados con `app/port/scripts/gradle_locked.ps1` (cwd workspace root), sobre el
árbol con estos cambios:

| tarea | resultado |
|---|---|
| `:app:testBaseDebugUnitTest` | **78 tests, 0 fallos** (15 XML, 0 skipped) |
| `:app:assembleBaseDebug` | **BUILD SUCCESSFUL**; `app-base-armeabi-v7a-debug.apk` 15.788.171 B sha256 `2672FCD9AA5904A3E7A9827808A432949FD4EAB54B66DB61D59FD6FDEF716104` |
| APK de referencia «antes» (HEAD `b562690`) | 15.788.171 B sha256 `30DBE7BC04A5F406CCFB00CA6F2672D6316D1743D29FC2EDDD30BA4363FB3182` |
| auditoría no-GMS | **AUDIT PASS, exit 0** (§7.1) |

El APK conserva tamaño porque los cambios no añaden librerías; el hash cambia por el
`UhdApplication`/`StartupTrace`/lazy wiring.

### 7.1 No-GMS

`app/build.gradle.kts` no añade ninguna dependencia de Google Play Services; la auditoría
`audit_no_gms.ps1` se ejecutó sobre los APK base/full actuales y devolvió **AUDIT PASS (exit 0)**:

- `baseDebugRuntimeClasspath` y `fullDebugRuntimeClasspath`: PASS, ninguna coordenada GMS/Firebase/
  Cast/Billing.
- árbol de fuentes: 254 ficheros, PASS; 1 site allowlisted
  (`AndroidCapabilityProbe.kt:463`, sonda de presencia `com.google.android.gms` para el quirk
  `gms_available=false`, no una dependencia).
- APK dex: `app-base-arm64-v8a-debug.apk` y `app-full-arm64-v8a-debug.apk`, 13 dex entries cada
  uno, PASS sin strings de paquetes GMS.

La app no incluye artefacto GMS, no lo pide en runtime y el arranque no depende de GMS.

## 8. Comando exacto para completar la medición (una vez online)

El camino de una sola orden (conecta, instala, mide 5 arranques, guarda fases/crash/ANR/
screenshot y calcula el veredicto):

```powershell
pwsh -NoProfile -File app/port/scripts/device/measure_cold_start.ps1
```

Sale con código 0 si mediana <2500 ms y máximo ≤3000 ms; 1 si el gate falla (con la distribución
guardada); 2 si el dispositivo/APK no está disponible (INDETERMINADO). El equivalente manual:

```powershell
# 1) Despertar/ADB en el TV y conectar
adb connect 192.168.1.2:5555
adb devices -l                      # debe mostrar 'device' (no 'offline')

# 2) Instalar el APK de esta tarea (armeabi-v7a)
adb -s 192.168.1.2:5555 install -r -g "app/port/app/build/outputs/apk/base/debug/app-base-armeabi-v7a-debug.apk"

# 3) 5 arranques en frío con la misma metodología G2
1..5 | ForEach-Object {
  adb -s 192.168.1.2:5555 shell am force-stop com.hfrc.ottnavigator.uhdextreme
  Start-Sleep -Seconds 2
  adb -s 192.168.1.2:5555 shell am start -W -n com.hfrc.ottnavigator.uhdextreme/.MainActivity
  Start-Sleep -Seconds 2
}

# 4) Evidencia de fases + salud
adb -s 192.168.1.2:5555 logcat -d -s UHDSTARTUP
adb -s 192.168.1.2:5555 logcat -b crash -d
adb -s 192.168.1.2:5555 shell dumpsys activity lastanr
adb -s 192.168.1.2:5555 exec-out screencap -p > docs/devices/xiaomi-real/g2fix-launch.png
```

Criterio: mediana <2500 ms y máximo ≤3000 ms en las 5 muestras, `crash` vacío, `lastanr` sin ANR,
sin diálogo de permiso/GMS en el arranque. Si no se cumple, el resultado se documenta como FAIL con
la distribución y el cuello de botella, nunca como PASS.

## 9. Comandos y artefactos

```powershell
pwsh -NoProfile -File app/port/scripts/gradle_locked.ps1 `
  -Tasks ":app:testBaseDebugUnitTest :app:assembleBaseDebug"
pwsh -NoProfile -File app/port/scripts/audit_no_gms.ps1
adb devices -l
adb connect 192.168.1.2:5555
```

- Antes: `docs/devices/xiaomi-real/g2bis-coldstart-20261210T142636.txt`.
- Después: pendiente; no existe fichero de muestra nueva porque no hubo dispositivo.
- Script reproducible: `scripts/device/measure_cold_start.ps1` (una orden; escribe
  `docs/devices/xiaomi-real/g2fix-coldstart-<timestamp>.txt` y `.png`).

## 10. Archivos cambiados por t50

- `app/src/main/kotlin/.../StartupTrace.kt` (nuevo).
- `app/src/main/kotlin/.../UhdApplication.kt` (nuevo).
- `app/src/main/AndroidManifest.xml` (`android:name=".UhdApplication"`).
- `app/src/main/kotlin/.../AppGraph.kt` (lazy profile/ingest, initialize ligero, warm ingest,
  self-check diferido).
- `app/src/main/kotlin/.../MainActivity.kt` (instrumentación, `afterFirstDrawnFrame`, probe tras
  primer frame, selfcheck diferido, permiso al reproducir).
- `app/src/main/kotlin/.../ui/UhdApp.kt` (marca de primer frame, PlayerView lazy).
- `app/src/main/kotlin/.../PlaybackService.kt` (marca de service onCreate).
- `scripts/device/measure_cold_start.ps1` (medición reproducible de 5 cold starts).
- `docs/G2_STARTUP_FIX.md` (este documento).

Commit: `g2: cold start under 2.5s` (o la serie indicada en el reporte de t50) y push a
`origin/fix/playback`.
