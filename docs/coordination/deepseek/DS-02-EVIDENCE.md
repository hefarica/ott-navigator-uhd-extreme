# DS-02 — Procedencia de pruebas recientes (DeepSeek)

Estado de entrega: **propuesta verificable**, sin repetir tests ni abrir streams. Fecha de
recopilación: 2026-12-11/12, America/Bogota. Dispositivo usado: **emulator-5568**
(`sdk_gphone64_x86_64`, API33, x86_64, AVD `ott33`). **No hay ejecuciones en Xiaomi ni Fire TV.**

Los campos desconocidos se dejan **UNKNOWN**; no se infieren por cercanía de commits.

| # | Run | Fecha/hora aproximada | Commit de entrada | APK/hash | Dispositivo/ABI | Comando | Resultado | Recibo |
|---|---|---|---|---|---|---|---|---|
| 1 | TS real, soak 10 min | 2026-12-11 ~04:0x | UNKNOWN | UNKNOWN | emulator-5568 / x86_64 | soak ADB `UHDSTATS` 20 muestras | PLAYING, buffer~30 s, dropped 0 | `docs/devices/evidence/emulator-real-ts-soak-20261211.csv` |
| 2 | TS real >30 min con ENDED | 04:32–05:03 | `4b0a6f6` | UNKNOWN | emulator-5568 / x86_64 | monitor 20+20 muestras | PLAYING, un ENDED recuperado `live_ended_retry_1`, buffer~30 s, RSS 128–217 MB | `emulator-real-ended-retry-20261211.csv`, `emulator-real-ts-30min-20261211.csv` |
| 3 | HLS real 10 min | 05:25–05:35 | `3197863` | UNKNOWN | emulator-5568 / x86_64 | soak 20 muestras | PLAYING tras fix 302, buffer 22–35 s, RSS 133–155 MB, dropped 0 | `emulator-real-hls-soak-20261211.csv` |
| 4 | Corte de red 10 s sobre HLS | 05:36 | `3197863` | UNKNOWN | emulator-5568 / x86_64 | `svc wifi disable/enable` 10 s | siguió PLAYING, buffer 30→27→34 s | log de sesión en PLAYBACK_TEST.md |
| 5 | 50 zaps reales | 05:50 | UNKNOWN (código `4b0a6f6`/`3197863`) | UNKNOWN | emulator-5568 / x86_64 | receiver `DEBUG_COMMAND play` ×50 | 50/50 switches, 0 403/404/timeout, 0 crash; sesión intacta | `emulator-zap50-20261211.txt`, `real-zap50-channels.txt` |
| 6 | 20 cambios de calidad | 07:05–07:06 | `4fec8d9` | UNKNOWN | emulator-5568 / x86_64 | `DEBUG_COMMAND quality` ×20 | 20/20 switches PLAYING, buffer~30 s, RSS 137 MB, dropped 0 | `emulator-quality20-20261211.txt`, `.png` |
| 7 | Soak largo con estrés | 07:04–10:53 | `4fec8d9` | UNKNOWN | emulator-5568 / x86_64 | monitor 30 muestras | 3 h 49 min PLAYING, buffer 24–31 s, RSS 146–156 MB, 0 crash; dropped 12.819 **contaminado por input externo** | `emulator-2h-soak-20261211.csv`, `emulator-ui-3h.xml` |
| 8 | Release UI replica | 19:28 | `e2f2166` | base **C02C841B…407057** | emulator-5568 / x86_64 | install release + launch | home réplica fullscreen; sin stream | `replica-home-release-20261211.png` |
| 9 | Suite unitaria | 2026-12-12 ~01:2x | `24eadac` (árbol UI) | n/a | host Windows/JDK17 | `gradle_locked.ps1 :app:testBaseDebugUnitTest` | **107 tests, 0 fallos**; build 14m23s | `docs/coordination/deepseek/REA-0-VISUAL-REPORT-20261211.md` |

## Separación exigida

- **Emulador:** filas 1–8. Los 50 zaps y 20 cambios son de emulador, **no** de Xiaomi/Fire TV.
- **Xiaomi MiTV_AFMU1:** sin ejecución en esta entrega; ADB offline según rondas previas. No se
  acredita 50-zap, 200-zap ni 2 h.
- **Fire TV AFTKA:** ausente; sin ejecución.
- **200 zaps / 2 h / 3 ventanas de 10 s:** **NO EJECUTADOS**. No se convierten en PASS.
- **Stream del proveedor:** cerrado al handoff; `provider_stream=CLOSED` en el ACK.

## Incidencias que afectan la interpretación

1. El soak de 3 h 49 min recibió **5 `channel_up` externos en 5 s** (`10:58:50–55`); el
   dropped acumulado no se atribuye a la app. Marcado INDETERMINADO.
2. La sesión de 2 h fue interrumpida por input externo, no por crash de la app.
3. El emulador es API33 x86_64 con GMS; no sustituye Xiaomi/Fire TV ni un dispositivo sin GMS.
4. Los hashes de APK de las filas 1–7 no quedaron registrados en el recibo de esas sesiones;
   se marcan UNKNOWN. No se reconstruyen por inferencia. La fila 8 sí tiene hash de release.

## Entrega

- Este documento: `docs/coordination/deepseek/DS-02-EVIDENCE.md`.
- Copia para el coordinador: `C:\Users\HFRC\Downloads\UhdExtreme-Coordinacion\deepseek\DS-02-20261212\`.
- No se ejecutaron nuevos tests contra el proveedor ni se usó ott33 después del ACK.
