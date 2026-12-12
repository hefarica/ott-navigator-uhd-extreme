# Xiaomi 4K — alcance corregido (evidencia 2026-12-12)

## Identidad

- Dispositivo: **MiTV-AFMU1** (Xiaomi TV Stick 4K), Android 14/API 34, Amlogic S905X5M-K,
  Mali-G310, 2 GB, ABI armeabi-v7a.
- Panel: **LG TV SSCR2**, 3840×2160.

## Lo que SÍ es 4K

- `mBaseDisplayInfo`: **3840×2160**.
- `mActiveModeId=25`: **3840×2160 @ 50 Hz**.
- Modos 4K disponibles: 23/24/25/26/27/28/29/30.
- Panel/HDMI: **4K real**; decodificadores AV1/HEVC/Dolby Vision presentes.
- **No se pone en duda la salida 4K del stick.**

## Lo que NO es 4K: composición de UI

- `wm size`: `Physical size: 3840x2160` / **`Override size: 1920x1080`**.
- `ro.surface_flinger.max_graphics_width=1920`,
  `ro.surface_flinger.max_graphics_height=1080` (solo lectura).
- `wm size 3840x2160` + `wm density 320` + force-stop/relanzado:
  - `wm size` sigue mostrando **Override 1920×1080**.
  - `dumpsys window displays`: `init=3840x2160 640dpi`, pero
    **`cur=1920x1080` y `app=1920x1080`**.
  - `screencap`: **1920×1080**.
- Conclusión: en esta build Google TV 14 el override **es rechazado**, no es solo un
  screenshot ciego. No se puede certificar UI nativa 4K en este firmware sin root/firmware.

## Política de evidencia (corregida)

### Eje layout/geometría

- Un **override aceptado** (`wm size` muestra `Override size: 3840x2160` y
  `cur/app=3840x2160`) es evidencia válida de layout, en emulador o stick.
- En el emulador, 1080/1440/2160 con override son válidos para geometría, clipping,
  foco y 38 tags.
- En este Xiaomi el override es rechazado; por tanto **no hay evidencia 4K de UI en
  hardware**, solo 1080. No se declara 4K UI.

### Eje vídeo/calidad 4K

- Requiere panel 4K real + modo HDMI 3840×2160 confirmado + contenido 4K
  (AV1/HEVC) y medición de frames/decoder.
- El Xiaomi cumple panel/modo; **la calidad 4K de contenido no se ha medido**.
- t147/t148 siguen siendo **tier-1080p CAS/RCAS**, sin claim de 4K.

### Eje certificación de dispositivo

- Xiaomi: acceso y GPU/GLES verificados; **1/3 de presencia**, no certificación
  completa (faltan soak 2 h, RSS/2 GB, zapping 200 y calidad 4K).
- Fire TV 4K/box genérico: aportan **dispositivo**, no evidencia 4K de UI; Fire OS
  también usa UI lógica 1080.
- Certificación formal: **0/3** hasta completar los ejes anteriores.

## Decisiones

- **No se pide Fire TV “para desbloquear 4K UI”**: no lo desbloquea.
- **No se acepta un 4K falso**: panel/HDMI 4K se documenta; UI 1080 se declara.
- **Biblioteca**: `IngestUiState` sin VOD es **ausencia de fuente**, no bug; no se
  inventan películas/series.
- REA-0 permanece **OPEN**.
