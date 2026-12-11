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
