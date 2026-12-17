# T109 — Home Settings: General y Acerca con datos reales

Fecha: 2026-12-12. Base t108/B6D6. No se instaló; t110 verifica. **Sin PASS.**

## Implementación

- `SettingsPanel` → **General** abre `HomePanel.GENERAL` (nuevo); **Acerca de la aplicación**
  abre el nuevo `AboutPanel(state)` (antes era un diálogo con versión fija `0.1.0`).
- Catálogo UI puro `ui/GeneralAboutCatalog.kt` con labels/orden t68:
  - General: Idioma, formato 12 h, nivel de experiencia, perfiles, copia/restauración,
    copia actual, integración externa, ajustes del sistema, restablecer todo.
  - Acerca: Versión y número de instalación, Contactar, Privacy Policy, Preguntas frecuentes,
    Canal de actualización, Buscar actualizaciones.
- Datos reales mostrados:
  - General/Idioma: locale del sistema (`Locale.getDefault().toLanguageTag()`).
  - General/Ajustes del sistema: `store=<AppUiState.storeName>` + cifrado
    (`state.encryptionAvailable`) + fingerprint de perfil + fallos de probe.
  - General/Perfiles: `requiere premium (t68)` (evidencia observada, no gate inventado).
  - Acerca/Versión: `PackageManager` real (versionName + versionCode).
  - Acerca/subtítulo: fingerprint de perfil y fallos de probe.
  - Acerca/Canal: `UNKNOWN` con subtítulo `t68 observado: stable (no editable)`.
- Ninguna fila General/Acerca es clickable/focusable (`InfoPanel` es display-only); no hay
  controls sustentados por t68 para editar. No se tocó `settings/`, player, APE, proveedor ni
  studio. HomeFocus/geometría no se modificaron.

## Tests / build

- `:app:testBaseDebugUnitTest` exit 0: **141 tests / 0 fallos**.
- Nuevo `GeneralAboutCatalogTest` 4/0: labels/orden General y Acerca, todas las filas
  display-only, formatter de versión con UNKNOWN.
- `:app:assembleBaseRelease` exit 0.
- APK x86_64: **2.545.374 B**, SHA-256
  **2CEBD6EAEC5C7E5A16596A39AA4D47A86B10FEC8DEC2FDCA7CBE9A6728171FCD**.
- apksigner --verbose: v1/v2 true, 1 signer, exit 0.
- Freeze: `tools/rea0/frozen/uhd-extreme-home-t109-2CEBD6EA...1FCD.apk` + SHA256SUMS.
- B6D6/ECA34 intactos.

## Pendiente t110

Instalar 2CEB con autorización DS-06; abrir General y Acerca, comprobar labels/orden t68, datos
reales (store/cifrado/perfil/versión/build), filas UNKNOWN no enfocables, ausencia de valores/gates
inventados; geometría Home 1280x900/16:9. No se declara PASS.
