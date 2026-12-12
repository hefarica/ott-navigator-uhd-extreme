# REPORT t110 — General/Acerca (t109/APK 2CEB): **PASS**

Fecha: 2026-12-12 (America/Bogota) · `emulator-5568` (AVD ott33, API 33, x86_64) ·
APK verificado: **2CEB** (2.545.374 B, SHA-256 `2CEBD6EAEC5C7E5A16596A39AA4D47A86B10FEC8DEC2FDCA7CBE9A6728171FCD`).

## Resultado: **PASS**

General y Acerca abren con los labels/orden de t68, muestran datos reales (locale, store/cifrado/
perfil/probe, versión/build) y todas sus filas son display-only (UNKNOWN/INFO no enfocables). Sin
valores ni gates inventados; Home 1280×900/720p sin regresión.

| criterio | resultado | evidencia |
|---|---|---|
| Labels/orden t68; datos reales; UNKNOWN no enfocables | **PASS** | `t68-runtime-compare.json` (general/about exact=true); `package-facts.txt`; `values-gates-note.txt`; `non-focusable.txt` |
| 0 valores/gates inventados; settings/player/APE/studio intactos | **PASS** | `values-gates-note.txt`; `changed-files.txt` (solo UI/catálogo/tests/docs); studio intacto |
| Tests/build ejecutados; geometría Home conservada | **PASS** | 141/0; assemble exit 0; Home 1280×900 y 1280×720 `GEOMETRY_PASS/38/[]` |
| Hash/firma/autorización; sin provider/streams | **PASS** | host sha = device sha; apksigner v1/v2 1 firmante; auth 2CEB; 0 playback |

## Labels/orden t68 (runtime exacto)

- **General** (9 filas, exact_match): Idioma de la aplicación, Usar formato de 12 horas (am/pm),
  Nivel de experiencia del usuario, Perfiles de usuario, Copia de seguridad y restauración,
  Hacer copia de seguridad de la configuración actual…, Integración con servicios externos,
  Ajustes del sistema, Restablecer todos los ajustes.
- **Acerca** (6 filas, exact_match): Versión y número de instalación, Contactar con el
  desarrollador, Privacy Policy, Preguntas frecuentes, Canal de actualización, Buscar
  actualizaciones.
- Comparación contra `04e_general.xml`/`06b_acerca.xml` de t68; sin missing/extra.

## Datos reales (runtime vs fuente independiente)

- **Versión/build**: UI `0.1.0-phase1-base (1)`; `dumpsys package` →
  `versionName=0.1.0-phase1-base`, `versionCode=1` (match exacto). `packageVersion()` lee
  `PackageManager`; no hay versión hardcodeada.
- **Idioma**: UI `es-ES`; `settings get system system_locales` = `es-ES`; sin locales por-app
  (`cmd locale get-app-locales` → `[]`). `Locale.getDefault().toLanguageTag()`.
- **Store/cifrado/perfil/probe**: `store=uhd_profile_encrypted · cifrado=sí`;
  `perfil=7148e6dbc2fa9710 · fallos probe=0`. Valores de `AppUiState.storeName`,
  `encryptionAvailable`, `profileFingerprint` (16 hex) y `probeFailureCount`.
- **Perfiles** → `requiere premium (t68)` (nota observada de t68, no gate).
- **Canal de actualización** → `UNKNOWN`, subtítulo `t68 observado: stable (no editable)`;
  no se fabrica el valor "stable".

## UNKNOWN/INFO no enfocables

`non-focusable.txt`: en `general.xml` y `acerca.xml` **ninguna** fila tiene ancestro
`clickable/focusable` (solo el glifo de back de la cabecera). `InfoPanel` no añade clickable/
focusable; `GeneralAboutCatalog.isEditable()` devuelve false para todas.

## 0 valores/gates inventados

`values-gates-note.txt`: `GeneralAboutCatalog` no tiene `settingId`/`gateId`; `isEditable=false`.
Versión/build desde `PackageManager`; locale desde `Locale`; store/cifrado/perfil/probe desde
`AppUiState`; canal `UNKNOWN`; perfiles con nota `(t68)`. `changed-files.txt`: solo
`ui/OriginalHome.kt`, `ui/GeneralAboutCatalog.kt`, tests y docs; nada de `settings/`, player, APE,
ingest/proveedor ni studio.

## Integridad / dispositivo

- Host sha256 = device sha256 = `2cebd6ea…1fcd`; `apksigner` exit 0 (Verifies, v1/v2, 1 firmante,
  cert `e1885ea2…c9d4029`); `install -r -g` exit 0.
- `DS-06-LEAD-AUTHORIZATION-2CEB.md` nombra el hash y `emulator-5568`.
- `studio.scillarium.ottnavigator`: misma ruta antes/después, nunca lanzado.
- Sin proveedor/streams; 0 marcadores `UHDSWITCH result=requested`/`UHDSTATS`.
- `wm size/density` restaurados a Physical 1280×900/160; Home 1280×900 y 1280×720@160 →
  `GEOMETRY_PASS/38/[]`.

## Evidencia

`app/port/docs/devices/emulator-ott33/t110-general-about/`:
`t68-runtime-compare.json`, `package-facts.txt`, `values-gates-note.txt`, `non-focusable.txt`,
`changed-files.txt`, `general.xml/png`, `acerca.xml/png`, `settings.xml`, `home.xml`,
`home-geometry-1280x900.xml/png` + `verify-1280x900.json`, `home-geometry-1280x720.xml/png` +
`verify-1280x720.json`, `apksigner.txt`, `authorization.txt`, `install.txt`, `gradle.log`,
`EVIDENCE-SHA256.txt`, este informe.

## Límites

- Solo `emulator-5568` (API 33 x86_64); 0 PASS de Mi TV/Fire TV/genérico.
- Comparación t68 XML/semántica; apariencia PNG no comparada.
- Store/fingerprint/probe se leen del estado de la app (no hay acceso directo al store cifrado en
  build release); la verificación independiente cubre versión/build/locale y la coherencia de los
  valores con el código que los produce.
- Sin commits (AGENTS.md).
