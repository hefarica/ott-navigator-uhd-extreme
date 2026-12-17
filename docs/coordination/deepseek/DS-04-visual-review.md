# DS-04 — revisión visual independiente

**Tarea:** `DEEPSEEK-VISUAL-REQUEST.md` (borrador DS-04, NO_ACK).
**Fecha:** 2026-12-11/12, America/Bogota.
**Checkout:** `app/port`, rama `fix/playback`, HEAD **`24eadac`**; árbol de trabajo con 51
cambios no publicados (propuesta UI/REA). El paquete del coordinador está basado en
`c74a93d`/`acc790b`; **no se ha reseteado ni fusionado nada**.

## 1. Verificación del paquete

- `SHA256SUMS.txt`: **12/12 archivos MATCH** (el ZIP contiene 13 archivos, el propio manifiesto
  no se hashea).
- `python -B tools/test-visual-contract.py`: **18/18 OK, exit 0**; alcance sintético, no
  candidato.
- Referencia `27_inicio.xml`: SHA-256 `762c5c3b304ca08e6b7e07a19f0bf60214a3bbcd7e1b4530e7d5b9485cc8aea9`
  (coincide con VISUAL-SSOT); `verify-home-layout.py --mode reference`: **exit 0, issues=[]**.
- `--mode candidate`: **NO EJECUTADO**. No hay candidato con los tags/geometría exigidos.
- Contrato: **38 elementos**, 38 `candidate_test_tag`; 6 accesos, 7 slots, 2 textos dinámicos.

## 2. Cambio concurrente que invalida parte del diagnóstico del paquete

El paquete describe `UhdApp.kt:78–117` como cuatro pestañas técnicas. Eso era cierto en
`c74a93d`, pero en el HEAD actual **`UhdApp.kt:78–82` ya delega en `OriginalHome`**. El código
de las pestañas antiguas sigue en el archivo (Header/TabRow/PlayerScreen/SettingsScreen/
ProfileScreen) pero **no es la pantalla de entrada**. Por tanto:

- U01/U02 del `UI-PARITY-MATRIX` del paquete ya no son "FALTA ruta Home" en el HEAD; hay una
  ruta Home, pero **no cumple el contrato nuevo** (ver §4) y no tiene tags semánticos.
- No se debe reintroducir el header/tab técnico; el código antiguo debe quedar como
  `DiagnosticsRoute`/`PlayerRoute` si se conserva.
- Hay cambios sin commitear en `OriginalHome.kt`, `HomeLayout.kt`, `HomeLayoutTest.kt` y docs;
  el coordinador debe integrarlos o descartarlos explícitamente, no aplicar el paquete encima a
  ciegas.

## 3. Mapa de reutilización (sin segunda implementación)

| Componente actual | Reutilización propuesta | Límite |
|---|---|---|
| `UiActions` (`UhdApp.kt:50–68`) | Mantener como contrato de comandos de rutas: Play/Pause, PiP, calidad, siguiente, settings, ingest, EPG, catch-up | No añadir una segunda sesión de player |
| `AppUiState` (`UiState.kt`) | Fuente única de `ingest`, `playback`, `profile`, settings; `Home`/paneles leen el mismo estado | No duplicar listas ni estado de proveedor en la Home |
| `IngestScreen.kt:60–235` | Reutilizar `PanelForm`/`ExternalPlaylistForm` en `ProviderRoute` y `SettingsRoute > Proveedor` | Separar formulario de la navegación de canales |
| `IngestScreen.kt:270–330` | `CategoriesPane`/`StreamsPane` como cuerpo de `LiveRoute` y `SearchRoute` | Los tags/estilos se ponen en la ruta, no dentro del motor |
| `IngestScreen.kt:474–598` | `EpgPane`/`EpgRow` como cuerpo de `GuideRoute`; catch-up existente | No afirmar DRM ni catch-up no probado |
| `SettingsCatalog.kt:53–411` | Catálogo técnico reutilizable como `Advanced/DiagnosticsRoute`; `rowsIn`/`sections` se adaptan a las 12 secciones originales | El catálogo actual no es el índice de 14 filas del original |
| `PlaybackService`/`PlaybackController` | Único dueño de Media3/sesión; `PlaybackRoute` solo conecta la Surface y acciones | No crear ExoPlayer en Home ni en paneles |
| `MainActivity`/`AppGraph` | Mantener binding, probe, ingest controller y crash reporter | No cambiar contratos de servicio sin gate |
| `ProfileScreen` (`UhdApp.kt:401`) | `DiagnosticsRoute` (device profile, probing, cuota, self-check) | No dejar diagnósticos permanentes en Home |

Rutas propuestas (nombres, no implementación): `HomeRoute`, `LiveRoute`, `GuideRoute`,
`LibraryRoute`, `RadioRoute`, `SearchRoute`, `SettingsRoute`, `ProviderRoute`, `PlaybackRoute`,
`DiagnosticsRoute`. Un `NavigatorHost` con `rememberSaveable` de ruta + foco por ID; BACK
inverso por pila, sin recrear la sesión.

## 4. Brechas geométricas contra el contrato de 38 elementos

Comparación con el diseño actual (`HomeLayout.kt`, tags ausentes):

| Elemento | Contrato medido 1280×900 | Implementación actual | Brecha |
|---|---|---|---|
| Rail | 48 px (3.75 %), 7 slots de 48 px, iconos 36×36, centros cada 50 px | 3.8 % (~48.64 px), item 48 px, icono 26 sp, paso 48 px | Δ ancho 0.64 px; icono −10 px; paso −2 px |
| Grupo principal | 360×148 en (484,346); centro y=420 | ancho 3×120.3; centro y=427.5; alto 108 px | Δy +7.5 px (0.83 pp); alto −40 px |
| Icono principal | 72×72 | 60 px | −12 px (−16.7 %) |
| Etiqueta principal | caja 112×52 | texto 22 sp, sin caja de 112×52 | falta caja/medida |
| Grupo secundario | 264×78 en (532,730); centro y=769 | ancho 3×88.3; centro y=769.5; alto 67.5 | centro OK; alto −10.5 px |
| Icono secundario | 38×38 | 28 px | −10 px (−26 %) |
| Etiqueta secundaria | caja 84×38 | texto 15 sp, sin caja | falta caja/medida |
| Reloj/fecha | borde derecho 1236; margen 44; top 32 | end 43.52; top 31.5 | dentro de tolerancia |
| Tags | 38 `uhd_home_*` | **0 tags Home**; solo 2 menciones de semantics en todo el código | candidato no verificable |
| Assets | propios/autorizados; no copiar del original | Fira/MDI/fondo extraídos del APK | **BLOQUEANTE de licencia/identidad** |

La proporción de iconos 72/38=1.8947 no se cumple (60/28=2.14). El test de relación fallaría.

## 5. Assets: bloqueo que debe resolverse antes de implementar

`VISUAL-SSOT.md §1` prohíbe copiar tipografías, fondos, iconos, marcas o mecanismos del
original; exige activos propios o autorizados. La implementación actual usa:

- `res/font/fira_condensed_regular.ttf`, `fira_condensed_semibold.ttf` (extraídos del APK).
- `res/font/mdi.ttf` (font de iconos del APK).
- `res/drawable-nodpi/ott_wallpaper.jpg` (fondo del APK).

Aunque Fira es OFL y MDI Apache, **la procedencia es el APK de referencia**, y el contrato nuevo
no autoriza su copia. Propuesta: seleccionar familia/iconos/fondo con licencia registrada y
procedencia independiente, o pedir autorización explícita al coordinador. Sin esto no se puede
marcar V2 ni proponer el APK como candidato.

## 6. Tags semánticos propuestos

El contrato ya define 38 tags; no hay que inventarlos. Deben exponerse con semántica Compose y
`testTagsAsResourceId` en la raíz para que `uiautomator` los vea. Mapa resumido:

| Grupo | Tags |
|---|---|
| Fondo/rail | `uhd_home_wallpaper`, `uhd_home_rail`, `uhd_home_rail_slot_1..7`, `uhd_home_rail_icon_1..7` |
| Grupos | `uhd_home_main_group`, `uhd_home_secondary_group` |
| Acciones | `uhd_home_live/guide/library/search/radio/settings` |
| Etiquetas | `uhd_home_<acción>_label` |
| Iconos | `uhd_home_<acción>_icon` |
| Dinámicos | `uhd_home_clock`, `uhd_home_date` |

Cada acción necesita `role=action`, habilitada, enfocable/clicable, una sola acción OK y un
`contentDescription` localizado distinto del `testTag`. El verificador rechaza tags duplicados,
ausentes, jerarquía incorrecta y cabecera técnica.

## 7. Pruebas propuestas (ninguna ejecutada en candidato)

1. **V0 identidad:** hash del APK/captura, rama/HEAD, `test-visual-contract.py` y reference PASS
   (ya ejecutados); candidato `--mode candidate` con XML real y hash.
2. **V1 geometría:** seis acciones, siete slots, 38 tags, rectángulos/tamaños, iconos 72/38,
   relación 1.8947, mismo aspect ratio; tolerancias JSON.
3. **V3 navegación DPAD:** por cada acceso `Home→focus→OK→ruta→BACK→Home`; foco restaurado por
   ID; abrir Ajustes no crea conexión; OK no inicia stream al enfocar.
4. **V4 acciones:** cada acceso abre una ruta real; no aparece header técnico; no hay enlace
   muerto; barra y accesos resuelven al mismo destino.
5. **Persistencia:** guardar/restaurar foco y último panel tras recrear; proveedor local fixture;
   ninguna credencial en logs.
6. **Proveedor local:** importar fixture de cuatro canales, una conexión, abrir/cerrar, reabrir;
   no panel real ni segundo stream.
7. **V5 ajustes:** las 12 secciones + Premium/Acerca; control/default/cambio/efecto/persistencia;
   restricciones declaradas.
8. **V6 resoluciones:** 1280×720/900, 1920×1080, 2560×1440, 3840×2160; mismo aspect ratio o
   `BLOCKED_NEEDS_NEW_REFERENCE`; medir densidad/insets.
9. **V7 no regresión:** suite actual 112/0, FeatureInventory 14/14, player/APE intactos.

## 8. Dependencias y shopping: incompatibilidades concretas

- `androidx.media3:*` **1.8.1**; Media3 1.9.0 sube minSdk a 23; no actualizar sin gate/API21.
- Compose **1.6.8**; `tv-material` 1.0.0; `activity-compose` 1.9.3; `tv-foundation` 1.0.0 exige
  minSdk23 y no se usa. La disponibilidad exacta de `focusRestorer`/focusGroup en 1.6.8 **debe
  verificarse contra el BOM/jars**, no asumirse por la documentación actual.
- `media3-effect` no está en el grafo; si se evalúa CAS/efectos, debe ser 1.8.1 y probar
  renderer/DRM/latencia; no importar aún.
- mpv-android: MIT wrapper, core mpv GPL/LGPL; ABI/API21 y NDK; no adoptar sin build/licencia.
- FFmpeg: LGPL/GPL según flags; LCEVCdec: términos adicionales/patentes; no adoptar.
- APE/IPTV Navigator PRO: licencia de distribución UNKNOWN; sólo API/recibos con autorización.
- El paquete no importó dependencias; así se mantiene.

## 9. Conclusión y bloqueo

- Paquete **verificado**: hashes 12/12, tests 18/18, reference PASS.
- **Candidate real ejecutado (offline)** contra el último dump de la réplica:
  `python tools/verify-home-layout.py --mode candidate --contract docs/HOME-LAYOUT-CONTRACT.json --xml docs/devices/evidence/replica-home-final-20261211.xml`
  → **exit 1**, `status=GEOMETRY_FAIL`, `reason="uhd_home_wallpaper: expected one node; found 0"`.
  El verificador aborta en el primer tag ausente; no llega a evaluar geometría, foco ni rutas.
  Recibos: `docs/devices/evidence/visual-candidate-rejection-20261211.json` y
  `visual-reference-20261211.json` (reference exit 0).
- **Candidato no aceptable**: sin tags, con geometría/iconos fuera de contrato y assets copiados
  del original; `--mode candidate` queda **FAIL (GEOMETRY_FAIL)**.
- REA-0 sigue OPEN; 0/3 dispositivos; no hay reserva de ott33 ni autorización de integración.
- No propongo diff productivo en DS-04. Antes de implementar: (a) sustituir assets, (b) fijar
  geometría 48/360×148/72/264×78/38, (c) añadir tags/semantics, (d) crear rutas reutilizando
  acciones/estado existentes, (e) ejecutar candidate + DPAD + persistencia.

**Estado DS-04: revisión entregada, sin cambios productivos, sin PASS.**
