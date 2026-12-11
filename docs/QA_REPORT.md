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
| **G4 primer frame / 30 min** | **TS 30 MIN OK; M3U8 10 MIN OK; primer frame FAIL; 2 h pendiente** | Panel real en emulador: TS **>30 min** (`04:32→05:03`) con un `ENDED` recuperado (`live_ended_retry_1`, fix `4b0a6f6`), buffer ~30 s, RSS 128–217 MB, dropped 0; **HLS real 10 min** tras el fix de redirect (`3197863`), buffer 22–35 s, RSS 133–155 MB, dropped 0, dos micro-BUFFERING recuperados. **Primer `PLAYING` ~6,2 s → no <4 s**. **No ejecutado**: 2 h, zap 50, sticks físicos. CSVs en [PLAYBACK_TEST.md](PLAYBACK_TEST.md). |
| **G5 zapping / calidad** | **PARCIAL (50 zaps OK; 20 cambios de variante pendientes)** | 50 `stream_id` reales cambiados por el receiver debug, serializados, `max_connections=1`: **50/50 switches**, 0 errores 403/404/timeout, 0 crashes, sesión intacta, canal final PLAYING. **No ejecutado**: 20 cambios de variante, verificación visual por zap y sticks físicos. IDR exacto no expuesto por Media3 1.8.1 (documentado). |
| **G6 agresión / 2 h** | **PARCIAL (corte de red OK; 403/404/timeout y 2 h pendientes)** | **Corte de red 10 s** durante HLS real: siguió PLAYING, buffer ~30→27→34 s, sin diálogo/error/crash. Reintentos 5xx/timeout y refresh 401/403 están testeados con loopback; 403/404 reales forzados y 2 h en cada stick **no ejecutados**. |
| **G7 cierre / endurecimiento** | **PARCIAL** | APK release **firmada y verificada** con `apksigner` (6 APK, cert `e1885ea2…`), `dist/` actualizado; CI GitHub Actions añadido y **ejecutado en verde**: run [`48736116655`](https://github.com/hefarica/ott-navigator-uhd-extreme/actions/runs/48736116655), jobs *Android build + unit tests* y *PHP contract/metadata/EPG* en `success` (2026-12-11T07:24–07:27Z); `docs/QA_REPORT.md` y README de instalación; 26 `@Ignore` documentados como ESTIMADO en `docs/UNRESOLVED.md`. **Falta**: crash reporting estructurado y toda la verificación en dispositivo/2 h. |

## APK de referencia (HEAD `3197863`, fixes panel + datasource + ENDED + redirect)

| Variante | Bytes | sha256 |
|---|---:|---|
| base release firmada | 2.150.772 | `75D012ECE0183BFAE5301677943B510B8055D4833567B9E64F3771C9EEC57374` |
| full release firmada | 2.150.776 | `448E063545317E319BA095BFC232C0B94C7936CC20D0A7F12827E849A565046E` |

`apksigner verify` exit 0; `audit_no_gms` PASS; size gate 2,05 MiB/ABI. Detalle en
`ACCEPTANCE.md` §7 y `STATE.md` §12.

## Reanudación exacta

1. Despertar el Xiaomi, activar depuración ADB y `adb connect 192.168.1.2:5555`.
2. `pwsh -NoProfile -File scripts/device/measure_cold_start.ps1` (G2).
3. Instalar `dist/app-base-armeabi-v7a-release-signed.apk` y ejecutar el soak TS/HLS de
   30 min + zap 50 + corte de red 10 s (G4–G6) con `scripts/device/acceptance.ps1`.
4. Fire TV/genérico: mismas pruebas cuando aparezcan en LAN/USB.
5. Panel real: HTTPS :25463 sigue sin listener; app login/sesión requiere dispositivo.
