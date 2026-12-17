# T153 — Home: reloj/fecha completos en 1080/1440/2160

Fecha: 2026-12-12. Base t139/AE2A · APK **91AD**. t154 verifica con capturas. **Sin PASS visual.**

## Diagnóstico

A 720/900 el texto cabía; a 1080/1440/2160 el reloj se recortaba (`14:5`) y la fecha perdía el
mes (`sábado, 12`) porque el texto se dibujaba con el tamaño base sin ajuste al ancho de su caja.

## Implementación

- `ClockTextFormatter` puro:
  - patrones fijos `HH:mm` y `EEEE, d MMMM` (es-ES);
  - `fitScale(textWidthPx, boxWidthPx)`: 1.0 si mide ≤98 % de la caja; si no,
    `box/text*0.96`, acotado a `[0.5,1.0]`.
- `Clock` mide el texto real con `rememberTextMeasurer()` (estilo/fuente/letterSpacing reales)
  contra `clockWidth`/`dateWidth` en píxeles, aplica `fitScale` y reduce **solo la fuente** dentro
  de las cajas existentes. `maxLines=1`, `softWrap=false`, `overflow=Clip`.
- El tracking de fecha se escala con la fuente para que la reducción sea proporcional.
- No se cambian: formato, colores, bounds (clock/date con sus cajas de contrato), 38 tags,
  HomeFocus/DPAD, geometría ni wallpaper. No se toca settings/player/APE/studio.
- 720/900 conservan sus cajas y, si el texto ya cabe, `fitScale=1` (sin regresión).

## Tests / build

- `:app:testBaseDebugUnitTest` exit 0: **197 tests / 0 fallos**.
- Nuevo `ClockTextFormatterTest` 3/0: regex HH:mm, mes `diciembre` en fecha, fitScale
  (cabe no cambia, 120/100→0.8, mínimo 0.5, entrada inválida).
- `:app:assembleBaseRelease` exit 0.
- APK x86_64: **2.566.985 B**, SHA-256
  **91ADD8736D0AA22285CD7241F6700E701356B8CE74182DCA4635F865F81F413C**.
- apksigner --verbose: v1/v2 true, 1 signer, exit 0.
- Freeze: `tools/rea0/frozen/uhd-extreme-home-t153-91ADD873...413C.apk` + SHA256SUMS.
- AE2A/ECA34 intactos.

## Pendiente t154

Instalar 91AD con autorización DS-06 y capturar 720/900/1080/1440/2160: reloj completo
`HH:mm`, fecha completa con mes, cajas/38 tags/HomeFocus y geometría; publicar evidencia visual.
No se declara PASS.
