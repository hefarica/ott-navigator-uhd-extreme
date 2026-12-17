# UI PARITY MATRIX — 2026-12-11

| Función / elemento | Evidencia original | Implementación | Estado | Prueba |
|---|---|---|---|---|
| Fondo paisajístico full-screen | captura + cache 1920×1080 | `ott_wallpaper.jpg` | FUNCIONAL_VERIFICADA (fondo del APK, no dunas) | screenshot release |
| Rail 7 iconos | original-home XML/captura | `OriginalHome.kt` rail | FUNCIONAL_VERIFICADA | UI dump |
| Reloj/fecha es-ES | [1161,32]… | `Clock()` | FUNCIONAL_VERIFICADA | UI dump |
| 3 tiles principales | [488..840,430..482] | HomeCenter | FUNCIONAL_VERIFICADA | geometry delta ≤1 % horizontal |
| 3 secundarios | [534..794,768..806] | HomeBottom | FUNCIONAL_VERIFICADA | geometry |
| Live: proveedor/categorías/canales | original-live | LivePanel | FUNCIONAL_VERIFICADA | 26.557 canales reales |
| Reproducción desde Live | original player | PlayerLayer + Media3 | FUNCIONAL_VERIFICADA | PLAYING real |
| Ajustes: lista 14 filas | original-settings | SettingsPanel | PARCIAL (visual sí; subpáginas no) | screenshot |
| Proveedor | original | IngestScreen | FUNCIONAL_VERIFICADA (base) | — |
| Guía EPG | original | GuidePanel | PARCIAL | — |
| Biblioteca | original | LibraryPanel | STUB | — |
| Radio | original | RadioPanel | STUB | — |
| Buscar | original | SearchPanel | PARCIAL | — |
| Premium/Grabaciones/parental | original | filas/aviso | FALTA | — |
| D-pad/foco/BACK | original | clickable/focusable + BackHandler | PARCIAL | pendiente prueba TV |
| Multi-resolución | 720/1080/1440/2160 | fixed dp actual | PENDIENTE | UI dump por resolución |
| Sin publicidad/técnica en Home | original | cumple | FUNCIONAL_VERIFICADA | captura |

## Regla de estado

- FUNCIONAL_VERIFICADA: ejecutada y con evidencia de este repo.
- PARCIAL: presentación y parte del comportamiento, sin paridad completa.
- STUB: solo presentación o mensaje vacío.
- FALTA: no existe comportamiento.
- INDETERMINADA: no ejecutada en el entorno requerido.
