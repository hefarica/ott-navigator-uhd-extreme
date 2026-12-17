# ABR — dual EWMA (hls.js math) on Media3

Fecha: **2026-12-11** (America/Bogota). Rama `fix/playback`. Media3 **1.8.1**. Ámbito: calibración
ABR del `PlaybackController`; no cambia datasource, buffer ni switch queue de G4.

**Estado:** implementación y matemática probadas en local (**96/0 tests**). El comportamiento ABR
real en el Xiaomi queda **INDETERMINADO** (dispositivo offline); no se reclama PASS de ABR.

## 1. Qué se implementó

| pieza | archivo | función |
|---|---|---|
| `Ewma` puro | `app/src/main/kotlin/.../playback/net/Ewma.kt` | fórmula hls.js `alpha`, `sample`, `getEstimate` con corrección de sesgo |
| `DualEwmaEstimator` puro | `.../playback/net/DualEwmaEstimator.kt` | dos EWMA (3 s/9 s), filtro `minDelay`, default 500 kbps, `min(fast,slow)` |
| `DualEwmaBandwidthMeter` | `.../playback/net/DualEwmaBandwidthMeter.kt` | adaptador Media3 `BandwidthMeter`: recibe `TransferListener`, alimenta el estimador |
| calibración / plan | `.../playback/AbrCalibration.kt` | constantes hls.js, mapeo Media3, helper de veto de subida |
| cableado del player | `.../playback/PlaybackController.kt:135,139-146,154` | `setBandwidthMeter(abrPlan.meter)` + `AdaptiveTrackSelection.Factory` conservador |

`PlaybackController` también registra la calibración y el estimate con el tag `UHDABR`
(líneas 188 y 510), sin URL ni credenciales, para poder validar en dispositivo:

```
UHDABR meter=dual-ewma fast=3s slow=9s default=500000 bandwidthFraction=0.95 minIncreaseMs=10000 maxDecreaseMs=25000
UHDABR estimate_bps=<n> rung=<n>
```

## 2. Matemática (idéntica a hls.js `EWMA`)

```
alpha        = exp(-ln(2) / halfLifeSeconds)
adjAlpha     = alpha ^ weight                     (weight = duración en segundos)
estimate     = (1 - adjAlpha) * value + adjAlpha * estimate
totalWeight  = adjAlpha * totalWeight + weight
getEstimate  = estimate / (1 - alpha ^ totalWeight)   // corrección de sesgo
final        = min(fast.getEstimate(), slow.getEstimate())
```

- `halfLife=3 s` (fast) y `9 s` (slow) son defaults de hls.js, no números elegidos aquí.
- `default=500_000 bps` antes de que `minWeight=0.001 s` permita estimar.
- `sample(durationMs, bytes)` calcula `bps = bytes*8/(durationMs/1000)`; la duración es el
  `weight`.
- **Diferencia documentada con hls.js:** hls.js aplica
  `durationS = max(durationMs, min(50, bytes/100000))/1000` (clampea); esta implementación
  **filtra** muestras con `durationMs < 50` (requisito de esta tarea). Las muestras cortas no
  deforman la media; se registra como desviación consciente, no como equivalencia exacta.

Referencias: skill `hlsjs-internals-ewma-abr-math` y fuente oficial
`https://github.com/video-dev/hls.js/blob/master/src/utils/ewma-bandwidth-estimator.ts`.

## 3. Mapeo hls.js → Media3

| hls.js | valor | Media3 | valor / mecanismo | ¿equivalencia? |
|---|---|---|---|---|
| `abrEwmaFastLive/VoD` | 3 s | `Ewma.fast` (custom `BandwidthMeter`) | 3 s | **exacta** en el estimate |
| `abrEwmaSlowLive/VoD` | 9 s | `Ewma.slow` | 9 s | **exacta** en el estimate |
| `abrEwmaDefaultEstimate` | 500 000 bps | `DualEwmaEstimator` before `canEstimate` | 500 000 bps | **exacta** |
| `minDelayMs_` | 50 ms | `minDelayMs` filter | 50 ms, filter (hls.js clampa) | **parcial** (ver §2) |
| `minWeight_` | 0.001 s | `canEstimate()` | 0.001 s | **exacta** |
| `abrBandWidthFactor` | 0.95 | `AdaptiveTrackSelection.Factory(..., bandwidthFraction=0.95f)` | 0.95 | **aproximada**: Media3 usa un único fraction para filtrar formatos |
| `abrBandWidthUpFactor` | 0.7 | **no existe 1:1**; `AbrCalibration.upgradeVetoed` documenta la regla | 43 % de headroom | **no cableada** al selector; Media3 no expone factor de subida separado |
| `minDurationForQualityIncrease` | — | `AdaptiveTrackSelection.Factory` | 10 000 ms | valor conservador de esta calibración |
| `maxDurationForQualityDecrease` | — | `AdaptiveTrackSelection.Factory` | 25 000 ms | valor conservador de esta calibración |
| `maxStarvationDelay` / abandon rules | 4 s | **sin equivalente** en el selector Media3 | — | no garantizado |

`AdaptiveTrackSelection.DEFAULT_MIN_DURATION_TO_RETAIN_AFTER_DISCARD_MS` se conserva para el
descarte de buffer; no se cambia ningún clamp por modelo ni por nombre de dispositivo (LAW).

## 4. Qué se puede y qué no se puede garantizar

**Se puede garantizar (con tests locales):**
- la recurrencia EWMA, el peso temporal, la corrección de sesgo y `min(fast,slow)`;
- el default de 500 kbps antes de peso mínimo;
- el filtrado de muestras cortas;
- que el `AbrPlan` entrega **la misma instancia** del meter al contrato de cableado del player;
- que el proyecto compila y los 96 tests pasan.

**No se puede garantizar:**
- paridad exacta de **decisiones** con hls.js: Media3 no tiene `abrBandWidthUpFactor` separado,
  ni reglas de abandono de fragmento, ni la misma política de selección de nivel;
- que la subida de calidad necesite exactamente el 43 % de headroom de hls.js; el
  `bandwidthFraction=0.95` y los 10 s/25 s son una aproximación conservadora;
- comportamiento real en el Xiaomi (cambios de variante, rebuffering, convergencia) hasta tener
  dispositivo online; **INDETERMINADO**.

No se usa el nombre del modelo para limitar bitrate. El techo de reproducción sigue viniendo del
`DeviceProfile`/`BudgetPolicy` (p. ej. 2 GB nunca 6K), no de este archivo.

## 5. Tests

18 tests nuevos en `:app:testBaseDebugUnitTest` (total **96/0**):

| suite | tests |
|---|---|
| `EwmaTest` | alpha 3 s/9 s, corrección de sesgo, recurrencia ponderada, efecto del peso |
| `DualEwmaEstimatorTest` | default 500 kbps, filtro corto, muestra válida, `min(fast,slow)`, acumulación de peso, `canEstimate`, secuencia ascendente |
| `DualEwmaBandwidthMeterTest` | contrato `BandwidthMeter`, `sample` → estimate, muestra corta rechazada |
| `AbrCalibrationTest` | constantes hls.js, `AbrPlan` con la misma instancia de meter, veto de subida (`estimate*0.7 < bitrate`) |

Comando (serializado):

```powershell
pwsh -NoProfile -File app/port/scripts/gradle_locked.ps1 `
  -Tasks ":app:testBaseDebugUnitTest :app:assembleBaseDebug"
```

Resultado de esta ronda: `:app:testBaseDebugUnitTest` **BUILD SUCCESSFUL, 96 tests, 0 fallos**;
`:app:assembleBaseDebug` **BUILD SUCCESSFUL**; APK base armeabi-v7a 12.010.243 B sha256
`2D311FABAF5AF029158686CC0972CA517C8B10BFEBE7FC37C5AE791FFC465189` (el tamaño cambió respecto a
la evidencia anterior por el repackage incremental de AGP; los 13 dex están presentes).

## 6. Validación en dispositivo: qué falta

El Xiaomi sigue OFFLINE (ADB 5555 cerrado), así que no se puede observar el ABR real. Cuando
vuelva, la validación mínima es:

```powershell
adb connect 192.168.1.2:5555
adb -s 192.168.1.2:5555 install -r -g app/port/app/build/outputs/apk/base/debug/app-base-armeabi-v7a-debug.apk
adb -s 192.168.1.2:5555 logcat -c
# reproducir un HLS multinivel (TS/HLS del harness) y capturar:
adb -s 192.168.1.2:5555 logcat -d -s UHDABR UHDSTATS
```

Hay que comprobar que `estimate_bps` converge y que el `rung`/formato seleccionado cambia sin
rebuffering, crash ni ANR. Sin esas muestras el ABR en dispositivo queda **INDETERMINADO**; no se
reclama PASS.

## 7. Archivos de esta tarea

- `app/src/main/kotlin/.../playback/net/Ewma.kt`
- `app/src/main/kotlin/.../playback/net/DualEwmaEstimator.kt`
- `app/src/main/kotlin/.../playback/net/DualEwmaBandwidthMeter.kt`
- `app/src/main/kotlin/.../playback/AbrCalibration.kt`
- `app/src/main/kotlin/.../playback/PlaybackController.kt` (meter + factory + logs `UHDABR`)
- `app/src/test/kotlin/.../playback/net/{EwmaTest,DualEwmaEstimatorTest,DualEwmaBandwidthMeterTest}.kt`
- `app/src/test/kotlin/.../playback/AbrCalibrationTest.kt`
- `docs/ABR_CALIBRATION.md` (este documento)
- `docs/STATE.md` (nota de la calibración)
