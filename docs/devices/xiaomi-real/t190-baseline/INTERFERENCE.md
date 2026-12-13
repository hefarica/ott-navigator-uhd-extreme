# t190 — Interferencia de recurso compartido (registro medido)

Este archivo existe porque la línea base de t2 **no pudo completar su secuencia DPAD**. No es una disculpa: es el registro de un hecho medido, con timestamps, comandos y hashes, para que cualquier auditor pueda reconstruir por qué unos frames se descartaron.

**Recurso:** el stick físico `192.168.1.2:5555` (MiTV-AFMU1, Android 14), compartido con el equipo **`uhd-compat-three-devices`**, que opera el mismo dispositivo.
**Postura:** no se compite por el recurso ni se bloquea al otro equipo. Se detecta y se documenta (arbitraje del capitán del 2026-12-12 23:38:48).

---

## 1. Línea de tiempo (todo medido, hora local America/Bogota)

| Hora | Hecho | Evidencia |
|---|---|---|
| 23:11:17 | El paquete muere por instalación | `logcat -b events`: `I/am_kill [0,5938,com.hfrc.ottnavigator.uhdextreme,0,stop … due to installPackageLI]` |
| 23:23:24 | Reinstalación (`lastUpdateTime` coincide) | `dumpsys package` + `I/am_kill … due to installPackageLI` |
| **23:33:0x** | **Captura VÁLIDA de divergencia** (Home, foco en `Emisión en directo`) | `probes/probe_after_inicio.png` sha256 `b8b8a0bc…` |
| 23:33:15 | Actividad de build en el host | `app/port/app/.cxx/RelWithDebInfo/…/configure_fingerprint.bin` (3 ABIs) |
| 23:35:53 | Run 2 paso 0: Home correcto | `dumps/dump_000.xml` (posteriormente sobrescrito) |
| **23:36:05** | **Force-stop EXTERNO del paquete** durante el paso 1 | `I/am_kill (699): [0,7943,com.hfrc.ottnavigator.uhdextreme,50,stop com.hfrc.ottnavigator.uhdextreme due to from pid 9689]` |
| 23:35:59 | Paso 1 captura el **launcher de Android TV** | `dumps/dump_001.xml` (70 nodos, `com.google.android.apps.tv.launcherx`) |
| 23:36:27 | **Relanzamiento externo** de la app | `wm_create_activity` + `am_proc_start [0,8081,…]`; `sysui_multi_action …904,com.android.shell` |
| 23:37:28 | El otro equipo escribe su artefacto | `app/port/docs/devices/xiaomi-real/t191-uhdgl-verify/720p-surface-rss.txt` |
| 23:38:16 | El proceso de la app muere otra vez | `wm_finish_activity … proc died without state saved`; `am_foreground_service_stop …PlaybackService` |
| 23:38:49 | Arranca **Prime Video** en primer plano | `am_proc_start [0,8422,10055,com.amazon.amazonvideo.livingroom,…IgnitionActivity]` |
| 23:39:4x | Run 3 aborta en el **gate de preámbulo** | `steps_guarded.tsv`: `pidof` vacío, `mCurrentFocus=com.amazon.amazonvideo.livingroom` |

**No hubo crash de la app**: `logcat -b crash` vacío para `com.hfrc.*`. Las dos muertes fueron terminaciones externas/administrativas, no fallos del código.

---

## 2. Cambio de geometría durante la ventana (agravante)

La superficie `SPEC-INAPP-4K` cambió por sí sola entre capturas:

- 23:24 → rótulo `480p4x3  SAR 0.888889`
- 23:32 → rótulo `720p_SDR  SAR 1`

`wm size` se mantuvo en `Physical 3840x2160 / Override 1920x1080` y la densidad en `320` en mis dos lecturas. Por tanto el cambio observado es **de la superficie de prueba de la app / del contenido**, no del override del sistema. Aun así, dos capturas separadas por ese cambio **no son comparables en geometría**, y por eso la tabla de movimientos no se rellenó con ellas.

---

## 3. Qué se descartó y por qué (sin reciclar segmentos)

| Run | Movimientos | Resultado | Motivo del descarte |
|---|---|---|---|
| Run 1 (23:32) | 24 | 24 frames de `SPEC-INAPP-4K`, **0 nodos enfocados** | La app estaba en su superficie de banco, no en Home; los DPAD fueron consumidos por esa superficie (cambiaron su rótulo de modo) |
| Run 2 (23:35) | 1 de 24 | Paso 0 Home correcto; paso 1 launcher | Force-stop externo a las 23:36:05; el proceso murió entre keyevent y captura |
| Run 3 (23:39) | 0 de 8 | Abortado antes de emitir DPAD | Gate de preámbulo: paquete no corriendo, Prime Video en primer plano |

**Regla aplicada:** si el pid del paquete cambia dentro de un paso, o la superficie deja de ser Home, o `wm size`/`wm density` cambian, el paso es `INVALID` y la unidad completa se descarta (`tools/dpad_capture_guarded.ps1`). No se reutilizó ningún segmento parcial como si fuera válido.

---

## 4. Salvaguardas que sí funcionaron

1. **Gate de preámbulo:** el run 3 se negó a enviar un solo keyevent porque la superficie no era Home (`PREAMBLE_FAILED`). Cero input inyectado en un estado no verificado.
2. **Integridad de binario:** `APK_SHA_START = APK_SHA_END = f87b0d48…8d42f` en el run 3 → **no hubo reinstalación** durante esa ventana.
3. **Cese de input:** tras confirmar a otro operador activo, **no se volvió a enviar `input`** al dispositivo. El último tap a ciegas (23:39, `180,1009`) cayó en Prime Video; se reporta como efecto colateral medido.

---

## 5. Impacto en t5 (heredado)

`t5` exige 200 movimientos DPAD válidos. Con este registro, la conclusión operativa es:

- El dispositivo **no tiene dueño único garantizable** por el capitán (no hay canal ni autoridad sobre `uhd-compat-three-devices`).
- Por tanto t5 debe ejecutarse **dentro de una ventana detectada**, con el método de sesión contigua en dispositivo (`/data/local/tmp/t190_run.sh`) y los tres gates (ventana, integridad, post-run).
- Si se agota el presupuesto sin ventana, `t5` debe entregarse **BLOCKED** con este archivo como evidencia, no con mediciones de una ventana contaminada.

Este archivo es evidencia de un recurso compartido. No acusa a nadie: el otro equipo estaba ejecutando su propio trabajo autorizado.
