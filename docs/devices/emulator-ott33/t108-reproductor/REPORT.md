# REPORT t108 — Reproductor t107/B6D6: **PASS**

Fecha: 2026-12-12 (America/Bogota) · `emulator-5568` (AVD ott33, API 33, x86_64) ·
APK verificado: **B6D6** (2.541.788 B, SHA-256 `B6D6245BBD6FBAF73F861CADE8DB3D5105392EF7A33E17BEA0B8035EA88A2E68`).

## Resultado: **PASS**

La sección Reproductor de B6D6 reproduce las etiquetas/orden de t62 (incluidas las 8 filas
REPRODUCCIÓN), refresca en vivo las mutaciones aceptadas, las persiste tras relanzar, mantiene las
filas UNKNOWN/INFO no enfocables y no inventa gates/valores. Home 1280×900/720p sin regresión.

| criterio | resultado | evidencia |
|---|---|---|
| Labels/orden t62 exactos (Zoom, %; (búfer, volumen); Codecs; 8 filas REPRODUCCIÓN) | **PASS** | `t62-runtime-compare.json` (top/imagen/codecs/interfaz exact=true), `t62-static-compare.json` (6/6 páginas present+monotonic) |
| 8 filas REPRODUCCIÓN INFO/UNKNOWN no enfocables | **PASS** | runtime top con las 8 en orden; `unknown-focusability.txt` (sin ancestro focusable) |
| Mutación buffer/toggle visible sin relanzar y persistente | **PASS** | buffer 30→60 visible en el mismo dump; show_quality No→Sí; tras relanzar 60/Sí |
| UNKNOWN no editable; gate documentado (no inventado) | **PASS** | UNKNOWN sin `clickable/focusable`; ninguna fila con `gateId`; `gate-note.txt` + `SettingsModelGatingTest 6/0` |
| Tests/build ejecutados | **PASS** | 141 tests/0 fallos; `assembleBaseRelease` exit 0 |
| Home 1280×900 y 16:9 sin regresión | **PASS** | `GEOMETRY_PASS/38/issues=[]` en ambos |
| Hash/firma/autorización; sin provider/studio | **PASS** | host sha = device sha; apksigner v1/v2 1 firmante; auth B6D6; studio intacto; 0 playback |

## Labels/orden t62 (runtime + estático)

- `t62-runtime-compare.json`: top, Imagen, Códecs e Interfaz → **exact_match=true**, sin missing/extra.
  Incluye `Zoom, %` y `Dónde mostrar el estado (búfer, volumen)` con coma.
- Códecs en orden t62: `Códec → Usar decodificador de audio de software → Calidad del códec de
  hardware → Activar corrección… → Selección por bitrate → Selección automática… → Reproductor
  externo`.
- `t62-static-compare.json`: las 6 páginas del catálogo tienen todos sus labels presentes y en
  orden monótono respecto a los XML t62 (08_reproductor_top2 + 15–19).
- Top runtime: 6 NAV + `Tamaño del búfer…` + **8 filas REPRODUCCIÓN** (Atrás, Detener, Entrar
  automáticamente, Sonido con pantalla apagada, Posición PiP, Tamaño PiP, Selección de códecs PiP,
  Retardo INFO) + Temporizador UNKNOWN, en el mismo orden que t62.

## Mutación visible + persistencia

- Tap en buffer: valor `30 → 60` en el mismo dump (toast `saved buffer_seconds = 60`), sin relanzar.
- Tap en `Mostrar calidad del flujo`: `No → Sí` en el mismo dump (toast `saved show_quality = true`).
- Tras force-stop + relanzar y volver a Ajustes→Reproductor: buffer `60` y show_quality `Sí`.
- Las filas usan `key = label + "#" + revision`, por lo que una mutación aceptada recrea la fila y
  refresca el valor; persiste vía `SettingsStore` (SharedPreferences `uhd_settings`).

## UNKNOWN/INFO no editables y gate

- `unknown-focusability.txt`: `Tamaño del búfer…` tiene ancestro focusable; las 7 filas UNKNOWN,
  `Retardo` (INFO) y `Temporizador` **no** tienen ancestro clickable/focusable.
- `gate-note.txt`: ninguno de los `settingId` de Reproductor tiene `gateId`; no se inventó ninguno.
  El panel consulta `gateState`/deshabilita si existiera; `SettingsModelGatingTest` 6/0 en el
  modelo. Gate documentado, no ejercitable en esta sección.

## Integridad / dispositivo

- Host sha256 = device sha256 = `b6d6245b…2e68`; `apksigner` exit 0 (Verifies, v1/v2, 1 firmante,
  cert `e1885ea2…c9d4029`); `install -r -g` exit 0.
- `DS-06-LEAD-AUTHORIZATION-B6D6.md` nombra el hash y `emulator-5568`.
- `studio.scillarium.ottnavigator`: misma ruta antes/después, nunca lanzado.
- Sin proveedor/streams; 0 marcadores `UHDSWITCH result=requested`/`UHDSTATS`.
- `wm size/density` restaurados a Physical 1280×900/160; Home 1280×900 y 1280×720@160 →
  `GEOMETRY_PASS/38/[]`.

## Evidencia

`app/port/docs/devices/emulator-ott33/t108-reproductor/`:
`t62-runtime-compare.json`, `t62-static-compare.json`, `unknown-focusability.txt`, `gate-note.txt`,
XML/PNG de Home/Settings/Reproductor/Imagen/Códecs/Interfaz antes y tras relanzar,
`verify-1280x900.json`, `verify-1280x720.json`, `apksigner.txt`, `authorization.txt`, `install.txt`,
`gradle.log`, `EVIDENCE-SHA256.txt`, este informe.

## Límites

- Solo `emulator-5568` (API 33 x86_64); 0 PASS de Mi TV/Fire TV/genérico.
- Comparación t62 XML/semántica; apariencia PNG no comparada.
- Se usó tap/ADB para navegar Ajustes→Reproductor; sin proveedor ni stream.
- Sin commits (AGENTS.md).
