# NAVIGATION GRAPH — Navigator 1.7.6.1 / UHD Extreme

## Referencia original (observada)

```
Home
├─ Live TV            → Proveedor → Categorías → Canales → Player
│                        └─ EPG del canal → Catch-up (si existe)
├─ Guía de TV          → Canales → Programación EPG → Player
├─ Biblioteca          → Todo / Favoritos / Carpetas → Película/Serie → Player
├─ Buscar              → Resultados canales/programas → Player
├─ Emisoras de radio   → Todas / Favoritas / Recientes → Audio
├─ Ajustes             → Proveedor
│                        Datos del proveedor
│                        Pantalla principal
│                        Estilo visual
│                        Ajustes de listas
│                        Reproductor
│                        Controles
│                        Tele-guía EPG
│                        Biblioteca multimedia
│                        Grabaciones (premium)
│                        Acceso y control parental
│                        General
│                        Premium
│                        Acerca de la aplicación
├─ Rail: Buscar / Live / Guía / Biblioteca / Radio / Ajustes / Power
└─ BACK: cierra panel/submenú → Home; segundo BACK en Home no abandona abruptamente
```

## Implementación actual

| Nodo | Entrada | Estado | Evidencia |
|---|---|---|---|
| Home | inicio | FUNCIONAL_VERIFICADA | `replica-home-release-20261211.png` |
| Rail | home | FUNCIONAL_VERIFICADA | UI dump `replica-home-final2` |
| Live panel | tile/rail | FUNCIONAL_VERIFICADA (proveedor real, 26.557 canales) | `replica-live-channels2` |
| Canales → Player | click canal | FUNCIONAL_VERIFICADA (PLAYING real) | `replica-player-20261211.png` |
| Player → Home | BACK | FUNCIONAL_VERIFICADA | captura/uso |
| Ajustes lista | tile/rail | PARCIAL (filas y estilo; varios destinos no tienen pantalla propia) | `replica-settings-20261211b` |
| Proveedor | Ajustes → Proveedor | FUNCIONAL_VERIFICADA (formulario ingest existente) | — |
| Guía | tile/rail | PARCIAL (carga EPG si hay stream seleccionado) | — |
| Biblioteca | tile/rail | STUB (sin datos VOD) | — |
| Radio | rail/fila | STUB (sin datos de emisoras) | — |
| Buscar | fila/rail | PARCIAL (filtra canales ya cargados) | — |
| Premium/Grabaciones/parental | Ajustes | FALTA (solo fila/aviso) | — |

## Reglas de foco y BACK

- Foco inicial: primer elemento del rail o el primer tile; nunca un campo de texto.
- DPAD mueve foco visible; OK activa; BACK cierra el panel superior.
- Estado del foco se restaura al volver de un panel cuando el original lo conserva.
- No se impone interacción táctil.

## Brechas abiertas

1. Submenús de Ajustes y persistencia de cada control.
2. Navegación EPG (eventos, filtros, catch-up).
3. Biblioteca VOD/Series y reanudación.
4. Radio en segundo plano/pantalla apagada.
5. Grabaciones, parental, premium y respaldo.
6. Foco/recorridos multi-resolución.
