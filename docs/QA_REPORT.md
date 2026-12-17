# QA_REPORT — puertas G0–G7 (estado real, 2026-12-11)

Este informe usa la numeración del primer prompt (compatibilidad → reproducción) y mapea
los entregables del segundo (`G1` verdad documental, `G3` firma) dentro de esas puertas.
**Ninguna fila de dispositivo/panel real se marca PASS sin una salida de comando que la
respalde.** Las filas sin ejecución se declaran INDETERMINADAS con el motivo y el comando
de reanudación.

| Puerta | Estado | Evidencia / motivo |
|---|---|---|
| **G0 acceso + inventario** | **PASS** | `docs/ACCESS.md`, `docs/AUDIT.md` (51 FUNCIONAL / 6 STUB / 0 ROTO / 6 FALTA); commits `5f008be`, `d7d15c6`; `git ls-remote` OK con `gh`. |
| **G1 compila + verdad documental** | **PASS** | Clean build t43: `clean :app:assembleBaseDebug :app:assembleFullDebug` exit 0, 257 tareas; 6 APK; `audit_no_gms` PASS; `check_apk_size` PASS. README/STATE corregidos (t45). |
| **G2 identidad / arranque** | **INDETERMINADA / FAIL cold start** | Xiaomi real corregido: `MiTV-AFMU1`, API 34, AMLS905X5M, armeabi-v7a, 2 GB. Cold starts reales: `4162/3760/4003/3840/3828 ms` → **0/5 < 2500 ms**. Emulador `sdk_gphone64_x86_64` (API33/4GB): `3911/3648/3648/2526/2851 ms` → **0/5 <2500**, sin crash/ANR de la app. Después: **ADB Xiaomi offline**; Fire TV/generic físico offline. **0 PASS de dispositivo/nombre de modelo.** |
| **G3 login real** | **HOST HTTP PASS; APP HTTP PASS (emulador); HTTPS INDETERMINADA** | Host: HTTP login 200 `auth=1`, 737 categorías, 26 525 canales; HTTPS :25463 sin handshake; credenciales inválidas → 513 (desviación del CDN). **App en emulador**: login real 737/26 525, `auth 1`, credenciales cifradas y **auto-login tras force-stop/relanzar** (fix `13275e9`). La app usa HTTP porque el panel no ofrece HTTPS operativo; riesgo documentado, cifrado en reposo. |
| **G4 primer frame / 30 min** | **TS 30min/3h49 y HLS 10min ejecutados; dropped de la sesión larga INDETERMINADO por input externo; primer frame FAIL** | Panel real emulador: TS >30 min limpio y sesión de 3 h 49 min con buffer 24–31 s, RSS 146–156 MB, 0 crashes/ANR. **La repetición limpia recibió 5 `channel_up` externos en 5 s (10:58:50–55) y quedó BUFFERING**, por lo que el dropped acumulado de la sesión larga (12.819) **no se atribuye a la app**: INDETERMINADO, no FAIL. HLS real 10 min tras redirect `3197863` (buffer 22–35 s, RSS 133–155 MB, dropped 0); 50 zaps + 20 cambios de calidad OK. Primer PLAYING ~6,2 s → no <4 s. **No ejecutado**: 2 h en sticks y denominador exacto de frames. |
| **G5 zapping / calidad** | **PARCIAL (50 zaps + 20 cambios de calidad OK; visual/audio y sticks pendientes)** | 50 `stream_id` reales cambiados por receiver debug, serializados, `max_connections=1`: 50/50 switches, 0 errores 403/404/timeout, 0 crashes, sesión intacta, canal final PLAYING. 20 cambios de calidad con `quality` (PROG_BLUE): 20/20 switches, stream PLAYING, buffer ~30 s, RSS 137 MB, dropped 0, sin crash. **No ejecutado**: captura visual/audio por cambio, conmutación HLS con IDR (Media3 no la expone) y sticks físicos. |
| **G6 agresión / 2 h** | **PARCIAL (corte de red OK; 403/404/timeout y 2 h pendientes)** | **Corte de red 10 s** durante HLS real: siguió PLAYING, buffer ~30→27→34 s, sin diálogo/error/crash. Reintentos 5xx/timeout y refresh 401/403 están testeados con loopback; 403/404 reales forzados y 2 h en cada stick **no ejecutados**. |
| **G7 cierre / endurecimiento** | **PARCIAL (CI + crash reporting OK; device/2 h pendientes)** | APK release firmada y verificada (6 APK, cert `e1885ea2…`); CI GitHub Actions ejecutado en verde (runs `48749755779`/`48758367236`, retry ante 429); **crash reporting local ejecutado**: `UHDCRASH` escribió `files/crashes/crash-*.txt` con stack redactado y test JVM 3/3 (`docs/CRASH_REPORTING.md`); 26 `@Ignore` como ESTIMADO (`docs/UNRESOLVED.md`). **Falta**: 2 h en sticks y confirmación de esos 26 valores contra el original. |

## APK de referencia (HEAD `e2f2166`, home réplica + fixes panel/datasource/ENDED/redirect/crash/quality)

| Variante | Bytes | sha256 |
|---|---:|---|
| base release firmada | 2.971.791 | `C02C841BCEFD47473647122F97864CCB40623E4D695A5C9ECF454C4ECA407057` |
| full release firmada | 2.971.801 | `D8BD13023DDBAC2946F295762711B775CFBA4094BB459CC0D8E0FB2B2A9689AA` |

`apksigner verify` exit 0; `audit_no_gms` PASS; size gate 2,05 MiB/ABI. Detalle en
`ACCEPTANCE.md` §7 y `STATE.md` §12.

## Reanudación exacta

1. Despertar el Xiaomi, activar depuración ADB y `adb connect 192.168.1.2:5555`.
2. `pwsh -NoProfile -File scripts/device/measure_cold_start.ps1` (G2).
3. Instalar `dist/app-base-armeabi-v7a-release-signed.apk` y ejecutar el soak TS/HLS de
   30 min + zap 50 + corte de red 10 s (G4–G6) con `scripts/device/acceptance.ps1`.
4. Fire TV/genérico: mismas pruebas cuando aparezcan en LAN/USB.
5. Panel real: HTTPS :25463 sigue sin listener; app login/sesión requiere dispositivo.


