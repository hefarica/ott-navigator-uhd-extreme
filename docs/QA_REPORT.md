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
| **G4 primer frame / 30 min** | **TS 30 MIN OK (emulador, con auto-recovery); primer frame FAIL; M3U8 pendiente** | G4 t47 + ABR t52 + JWT t55; tests `:core:net` 77/0, `:app` 103/0. **Canal real del panel en emulador**: sesión **>30 min** (`04:32→05:03`), un `ENDED` del proveedor a los 14 min recuperado con `live_ended_retry_1` (fix `4b0a6f6`), buffer **~30 s**, RSS **128–217 MB**, **dropped 0**, thermal NONE, 0 crashes/ANR. **Primer `PLAYING` ~6,2 s → no cumple <4 s**. **No ejecutado**: M3U8 real, 2 h, zap 50, sticks físicos. CSVs en [PLAYBACK_TEST.md](PLAYBACK_TEST.md). |
| **G5 zapping / calidad** | **INDETERMINADA** | `ZapContract`/cola de cambios estáticos verdes; 50 zappings reales y 20 cambios de variante **no ejecutados** (Xiaomi offline). IDR exacto no expuesto por Media3 1.8.1 (documentado). |
| **G6 agresión / 2 h** | **INDETERMINADA** | Reintentos 5xx/timeout y refresh 401/403 implementados y testeados con loopback; corte de red real, 403 real del panel y 2 h en cada stick **no ejecutados**. 0 crashes/ANR no se puede afirmar sin dispositivo. |
| **G7 cierre / endurecimiento** | **PARCIAL** | APK release **firmada y verificada** con `apksigner` (6 APK, cert `e1885ea2…`), `dist/` actualizado; CI GitHub Actions añadido y **ejecutado en verde**: run [`48736116655`](https://github.com/hefarica/ott-navigator-uhd-extreme/actions/runs/48736116655), jobs *Android build + unit tests* y *PHP contract/metadata/EPG* en `success` (2026-12-11T07:24–07:27Z); `docs/QA_REPORT.md` y README de instalación; 26 `@Ignore` documentados como ESTIMADO en `docs/UNRESOLVED.md`. **Falta**: crash reporting estructurado y toda la verificación en dispositivo/2 h. |

## APK de referencia (HEAD `4b0a6f6`, fixes panel + datasource + ENDED)

| Variante | Bytes | sha256 |
|---|---:|---|
| base release firmada | 2.150.176 | `BEFB5BA36A4ECDB99914E19D7D1DBA56ABB789AA89AF6CFFA2B5C789E97E85C0` |
| full release firmada | 2.150.162 | `8A97FF0A84FECF477F13E17036872DDAB5ACEC2A253A65496B543E24BFA8B455` |

`apksigner verify` exit 0; `audit_no_gms` PASS; size gate 2,05 MiB/ABI. Detalle en
`ACCEPTANCE.md` §7 y `STATE.md` §12.

## Reanudación exacta

1. Despertar el Xiaomi, activar depuración ADB y `adb connect 192.168.1.2:5555`.
2. `pwsh -NoProfile -File scripts/device/measure_cold_start.ps1` (G2).
3. Instalar `dist/app-base-armeabi-v7a-release-signed.apk` y ejecutar el soak TS/HLS de
   30 min + zap 50 + corte de red 10 s (G4–G6) con `scripts/device/acceptance.ps1`.
4. Fire TV/genérico: mismas pruebas cuando aparezcan en LAN/USB.
5. Panel real: HTTPS :25463 sigue sin listener; app login/sesión requiere dispositivo.
