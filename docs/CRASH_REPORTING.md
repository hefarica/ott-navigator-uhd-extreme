# CRASH_REPORTING — local, offline, redacted

`UhdApplication.onCreate` instala `CrashReporter` (G7). No usa GMS, red ni servicios externos.

## Qué hace

- Captura excepciones no manejadas con `Thread.setDefaultUncaughtExceptionHandler`.
- Escribe **un** archivo de texto acotado a 64 KiB en
  `filesDir/crashes/crash-<epochMillis>.txt`:
  `app`, `version`, `sdk`, `device`, `time`, `thread` y el stack trace **redactado** con
  `CrashRedactor` (user:pass de URLs, `username`/`password`/`token`/`api_key` en query,
  `Authorization: Bearer …`).
- Después delega en el handler anterior: el proceso sigue crasheando igual; el reporte no
  cambia el comportamiento.
- Log de una línea: `UHDCRASH: crash report written to <file>`; nunca se sube nada.

## Cómo leerlo

```bash
adb shell run-as com.hfrc.ottnavigator.uhdextreme ls files/crashes
adb shell run-as com.hfrc.ottnavigator.uhdextreme cat files/crashes/crash-*.txt
adb logcat -d -s UHDCRASH
```

En release no es debuggable: usa un build de diagnóstico o `adb pull` del sandbox si el
dispositivo lo permite. El reporte **no sustituye** a `logcat -b crash`; complementa la evidencia
local para G6/G7.

## Límites

- La redacción es textual y best-effort, no una frontera de seguridad: un secreto con formato
  inesperado podría sobrevivir. Por eso el archivo es local y no se publica.
- No captura ANR nativos del sistema ni crashes fuera del proceso de la app (p. ej. crashes de
  MediaCodec que el player ya convierte en `PlaybackException`).
- No hay rotación automática: los reportes se acumulan hasta que el usuario los borra.
## Ejecución verificada (2026-12-11, emulador API33)

- Comando debug `crash` en el receiver => excepción no capturada intencional.
- `UHDCRASH: crash report written to crash-1796989142400.txt`; el proceso murió (esperado).
- Archivo: `app` / `version` / `sdk=33` / `device=Google sdk_gphone64_x86_64` / `thread=main` + stack; sin credenciales.
- Evidencia copiada a `docs/devices/evidence/emulator-crash-report-20261211.txt`.
- El comando `crash` es **solo debug** (receiver no existe en release).

