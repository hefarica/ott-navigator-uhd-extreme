# Alcance de la réplica y licencias

Fecha: 2026-12-13. Este documento no sustituye asesoría legal; fija qué se copió,
qué se reimplementó y qué no puede distribuirse sin permiso.

## Código del proyecto

- **No existe un `LICENSE`/`COPYING` en la raíz del repo.** Los únicos archivos de
  licencia encontrados son de herramientas (`.tools/kotlinc`), de fuentes nativas
  (`native/sources/*`) y de assets de shaders (`module/shaders/.../LICENSES`).
- Por tanto **no hay una concesión de licencia del código propio declarada**. Hasta
  que el owner la publique, el código debe tratarse como **todos los derechos
  reservados**; no se distribuye como open source ni se reutiliza fuera de este repo.
- `docs/REA_LICENSES.md` es una auditoría de terceros, no la licencia del producto.

## Qué se replica de OTT Navigator 1.7.6.1

Se reconstruyó **comportamiento y geometría observable**, no código:

| Elemento | Base | Estado |
|---|---|---|
| Layout, proporciones, rail, tiles, foco | Medición de UI dump/XML y capturas | Reimplementado en Compose propio |
| Colores, tipografía, jerarquía | Observación visual | Reimplementado; fuentes con licencia abajo |
| Iconos | Material Design Icons (font) | Apache-2.0; glifos usados, no SVG propietario |
| Fondo paisajístico | Extraído de `cache/image_cache` del APK original | **Riesgo**: uso privado de paridad; **no redistribuir** sin licencia/permiso |
| Textos/etiquetas de menús | Observación del producto | Nombres funcionales; no se copia código |
| Motor de reproducción | Media3 + shaders propios/MIT | No proviene del APK original |

**No se copió código, dex, recursos XML propietarios ni iconos SVG del APK.** El
fondo y la identidad visual del original siguen siendo material del titular; este
build es privado y no se declara afiliado, autorizado ni “copia exacta”.

## Terceros incluidos

- **Fira Sans Condensed**: SIL Open Font License 1.1 (`docs/devices/evidence/FIRA_SANS_OFL.txt`).
- **Material Design Icons**: Apache License 2.0.
- **CAS/RCAS/FSR/NIS/Anime4K**: MIT/Apache según los `LICENSES` del módulo de shaders.
- **Media3**: Apache-2.0.
- **FFmpeg/libmpv nativos**: no se empaquetan en el APK base; si se empaquetan, sus
  licencias LGPL/GPL aplican y el APK combinado cambia de régimen (ver `REA_LICENSES.md`).

## Condición de distribución

Antes de publicar un APK fuera del laboratorio:

1. Sustituir el fondo extraído por un recurso propio o licenciado, o obtener permiso
   escrito del titular.
2. Publicar la licencia del código propio (o declararlo propietario).
3. Revisar la identidad visual/marcas de OTT Navigator con el owner.
4. Si entra libmpv/FFmpeg GPL, tratar el APK como obra GPL y entregar la fuente
   correspondiente; no hacerlo con el build base actual.

Sin esos cuatro puntos, el repo es auditable técnicamente pero **no es un entregable
de distribución**.
