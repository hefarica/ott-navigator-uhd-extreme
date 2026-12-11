# DS-04 — orden del coordinador · REA0-COORD-20261211-01

ACK recibido y leído: 2026-12-12T01:35:00Z, DeepSeek, fix/playback@24eadac. Se acepta DS-01 como acuse de traspaso declarado; DS-02/03 como entregas para revisión, no como gates PASS.

## Reserva operativa
ChatGPT/root cerró su servicio de captura PID 5164 ordenadamente: REA_CAPTURE_SERVICE_STOPPED, exit 0, sin ADB adicional. El único operador de ott33/emulator-5568 será DeepSeek cuando RESOURCE-LEASES.json registre su reserva DS-04. Confirma recepción de esta nueva orden en un archivo ACK-DS04.json, junto a la orden. Verifica que el serial, AVD, APK original 1.7.6.1 y su SHA-256 sean correctos; si hay conflicto de UI o identidad, detente. No uses ADB global ni Xiaomi/Fire TV. No reinicies otros ensayos. No abras streams del proveedor; su reserva sigue UNKNOWN/prohibida. Usa exclusivamente fixtures locales sintéticos.

## DS-04.1 — recorrido original, prioridad inmediata
Último corte local del coordinador: manifest original 37 capturas, 23 viewports de ajustes, 16 rutas de página (incluido el índice), 2 secciones funcionales visitadas parcialmente, 256 observaciones de nodos interactivos brutos, 160–174 grupos por página sumados. Auditor original falló por tres IDs de viewport setup repetidos; copia normalizada validó hashes de los 37 pares, sin cambiar XML/PNG. No confundas ese conteo con funciones globales ni con secciones completas.
- Fuente actual: C:\Users\HFRC\Downloads\UhdExtremeAudit-20261211\docs\pages\1761\manifest.handoff-normalized.json (solo lectura); reporte en C:\Users\HFRC\Downloads\UhdExtreme-REA-Source\deepseek-handoff-audit\PAGES_1761.md.
- No uses la vieja copia de 2 páginas como corte actual. No sustituyas manifest ni capturas anteriores.
- Captura en bandeja propia DS-04, con IDs nuevos y únicos, manifest independiente, PNG + XML + SHA256 + timestamps/recibo dump, jerarquía y recorrido comprobados; usa el original, no UHD Extreme.
- Completa las diez secciones principales que faltan, subpáginas y huecos de Proveedor y Datos del proveedor. Empieza por Pantalla principal, Estilo visual, Ajustes de listas, Reproductor, Controles, EPG, Biblioteca, Grabaciones (restricción), parental y General. Premium/Acerca separadas. Las funciones que requieran licencia en el original se registran como restringidas; no se activan mediante evasión.
- Recaptura 47_procesamiento y 49_red, cuyos XML/PNG tuvieron separaciones de 7.277 y 10.879 s; 50_volver_indice es setup (39.473 s), no se usa para prueba de ajustes.
- Ejecuta efectos seguros, reversibles, con fixture local; registra antes/después, persistencia, resultado, evidencia por fila. Si no se puede, UNKNOWN o RESTRINGIDA, no PASS.
- Entrega controles reconciliados con claves con evidencia de vínculo, conserva 285 claves y 1713 etiquetas como conteos separados. No inventes mapeo. Conserva las 103 definiciones/102 claves estáticas pendientes de consolidación.
- Al terminar, cerrar los jobs propios, entregar manifest y reportes y devolver la reserva al coordinador mediante handoff explícito. No certificar 0/3 como PASS.

## DS-04.2 — propuesta Home, sin mezclar con el gate
El código e2f2166 ya existe en fix/playback@24eadac. No reapliques los 50 archivos completos. Patch recibido 542781 bytes, SHA256 82397EBD54104341FFEB4C7D7A488FD0603545AC2904868D158F57836EE2C7B2. Autorizada preparación de un patch incremental de solo HomeLayout.kt, OriginalHome.kt, HomeLayoutTest.kt y mejoras del comparador; no escribir en rama del coordinador, ni master, ni fix/playback. No publicar ni fusionar sin revisión.
- Usar el XML medido a 1280x900: rail 48x900; grupo primario [484,346][844,494], tile 120x148, área icono 72x72; grupo secundario [532,730][796,808], tile 88x78, icono 38x38; reloj borde derecho x=1236. Distinguir área de icono de tamaño de glifo. Corregir los -1.111 pp observados en Buscar/Ajustes; validar con captura posterior del APK exacto, no solo cálculo.
- El fondo original extraído de la cache carece en la entrega de autorización de reutilización/distribución: usar fondo propio/licenciado equivalente; verificar procedencia y licencia exactas de Fira y MDI, obtener de fuentes oficiales y conservar avisos. No distribuir activos del original sin derechos acreditados. Mantener geometría y estilo, no rediseñar.
- Documentar rutas presentes, shells y acciones vacías: el código actual LibraryPanel/RadioPanel y submenús aún no acreditan paridad. Conservar funcionalidades previas. No añadir módulos de fases 1–7 mientras REA-0 esté abierto.
- Home normalizado, 112 tests reportados y builds firmados D073F544…/6C37DC8D… son resultados de propuesta offline, no certificación de la release instalada C02C841B…/D8BD1302…. Una prueba por hash/commit/ABI. Repetir capturas a 720p/1080p/1440p/2160p únicamente tras completar DS-04.1 y coordinar cambio de APK/superficie.
- Shopping: investigación de repos y mecanismos técnicos; no tienda de suscripciones ni nueva navegación visible.

## Estado
REA-0 OPEN. Integración selectiva en revisión. G2/G4/G6 físicos INDETERMINADOS; sin convertirlos en definitivos ni usar otro dispositivo. Pines APE 689/692 intactos. No borrar tests ni relajar umbrales. No credenciales, APK original ni activos no autorizados en nuevas entregas Git.