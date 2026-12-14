# Crystal 4K y el canal de referencia

**Para la interfaz original del Xiaomi usa la [variante Cristal 45 LAB-BRAIN 9.5.6](../../scripts/vpp/cristal/README.md).** Los controles de imagen y el laboratorio MP4 descritos abajo pertenecen al prototipo de Gradle.

La [medición del canal modelo](referencia-4k.json) comenzó el 13 de diciembre de 2026 a las 22:11:48 en Colombia. Se observó la reproducción existente del Xiaomi MiTV-AFMU1. El título no figuraba en la telemetría utilizada. Esta línea base precede a la instalación del cambio. Se conserva fuera del registro de aprobaciones.

## Qué se midió

| Indicador | Ventana 1 | Ventana 2 | Ventana 3 |
|---|---:|---:|---:|
| Intervalos de presentación de la capa | 500 | 500 | 500 |
| Frecuencia media en Hz | 49,99864 | 50,00052 | 50,00023 |
| P95 de intervalo en ms | 20,1454 | 20,1450 | 20,1548 |
| Intervalos mayores de 30 ms | 0 | 0 | 0 |
| Nuevos descartes del decodificador | 0 | 0 | 0 |
| Búfer mínimo en ms | 13.054 | 12.757 | 12.749 |
| Búfer máximo en ms | 13.509 | 13.164 | 13.100 |
| RAM RSS en MB | 171–172 | 172–174 | 152–175 |

- Vídeo HEVC 3840×2160, superficie 3840×2160, ruta declarada NATIVE_DIRECT. Audio AAC con PCM y ajuste de 0 ms. Estado PLAYING y térmico NONE en las muestras.
- Las 30 consultas a la capa de vídeo indicaron DEVICE. La última cayó después de la tercera ventana. La lectura posterior de la misma capa indicó BT.2020, STD-B67 (HLG) y rango limitado. El búfer gráfico de 4096×2304 tenía recorte y destino de 3840×2160.
- Las muestras posteriores de red estimaron 29,3–29,7 Mb/s. El bitrate medio y pico de la pista eran desconocidos. La reserva alcanzaba el límite de 32 MiB y seguía por debajo de la meta temporal. Estos valores describen esa sesión y no se imponen a otros canales.
- Se deduplican los tiempos de presentación de SurfaceFlinger. Dos ventanas contiguas comparten un extremo. Los contadores de reproducción se leen a ambos lados de cada ventana. No se suman sus deltas de cuadros como si fuesen PTS únicos. La muestra no certifica HDR del panel, ausencia de cuadros repetidos ni textura, ruido o halos.

## Uso en el reproductor

Abre **Imagen** durante la reproducción. **Mostrar medidor** permite observar sin cambiar la política. **Crystal 4K · Todos los canales** se aplica al canal actual y a los siguientes mientras viva el controlador del servicio. **Automático** recupera la política previa y es la opción inicial. **Deportes · Sin efectos de la app** retira los efectos del reproductor.

Crystal solicita una superficie UHD y espera confirmación de tamaño. En SDR identificado, sin DRM, por debajo de UHD, con ruta GL y temperatura aceptable, usa una pasada espacial antes del escalado. Pondera vecinos opuestos según luminancia y crominancia, limita la salida al rango local y conserva alfa. Evita apilar realce y desenfoque. Mantiene la ruta sin filtro en UHD, HDR incluido HLG, Dolby Vision, transferencia desconocida, túnel, temperatura desconocida o elevada y ante información insuficiente. Si la plataforma rechaza GL, la app intenta retirar los efectos. Un fallo al retirar queda como estado desconocido.

El medidor compara los cuadros renderizados con los esperados a la frecuencia de cada fuente. Un canal de 25 fps estable puede alcanzar el 100 %. La referencia de 50 Hz no fuerza interpolación. Las ventanas de alrededor de diez segundos se descartan al cambiar la fuente, superficie, ruta, decodificador o cadencia, o al faltar datos. La app conserva aparte la primera ventana estable de decodificación UHD HLG a 50 fps sin efectos. El identificador del modelo enlaza cada muestra con la medición anterior.

La app retira el tratamiento ante descartes, dos muestras lentas consecutivas, déficit superior a dos cuadros por ventana, rebuffering tras el primer cuadro, error, cambio incompatible o pérdida de contadores tras estabilizarse. Mantiene la retirada en los reintentos del canal. El siguiente canal vuelve a evaluarse. Esta protección reduce el riesgo de degradación. El origen de red, la compresión y la resolución nativa siguen limitando el resultado.

### Cómo se comprueba la intervención

[Media3 1.8.1](https://github.com/androidx/media/blob/1.8.1/libraries/exoplayer/src/main/java/androidx/media3/exoplayer/video/MediaCodecVideoRenderer.java) decide al habilitar el renderizador si crea el grafo de vídeo. Una lista de efectos enviada más tarde puede quedar sin ejecutar. La app mantiene un reproductor y una fuente. El selector asigna vídeo a un solo renderizador entre la política habitual (AUTO), la salida sin grafo de efectos (DIRECT) y el filtro preparado antes de habilitarlo (EDGE). Un cambio puede requerir que el decodificador vuelva a arrancar. Las pruebas de laboratorio descartan esa transición.

El campo `videoSlot` identifica el renderizador habilitado. `filterDraws` contabiliza llamadas de dibujo que pasaron la comprobación de error GL desde el muestreo anterior. Si el filtro sigue sin actividad a los cinco segundos de reproducción, se solicita la retirada. Los datos de ejecución y de presentación se conservan por separado.

## Pruebas y evidencia

**Abrir MP4 local** sustituye la reproducción al confirmar el archivo. Usa un clip SDR autorizado, con una pista de vídeo, buscable y sin DRM. El control GL y la prueba de perfil MQF se habilitan tras observar reproducción estable sin efectos. Cada ensayo se limita a 30 s con comprobaciones en el muestreo periódico. El retorno MQF recrea el códec sin perfil y requiere observación del framework. Un retorno sin confirmar impide otra prueba en ese clip.

La sonda consulta diez claves de [Media Quality Framework](https://developer.android.com/training/tv/mqf) en API 36 o superior. Solo ofrece perfiles visibles y usa [KEY_PICTURE_PROFILE_ID](https://developer.android.com/reference/android/media/MediaFormat#KEY_PICTURE_PROFILE_ID) por flujo. Una coincidencia del observador de la aplicación no demuestra por sí sola un cambio visible. La ruta de fabricante consulta únicamente cuatro valores decimales de amvecm. No escribe en sysfs, no instala servicios privilegiados ni cambia ajustes globales. Con acceso insuficiente queda disponible el control GL explícito y, como respaldo, la reproducción sin tratamiento. Los rangos del fabricante se consideran desconocidos. Véanse [TVSettingsPro](https://github.com/deekshith0509/TVSettingsPro) y el [caso de bypass DV](https://github.com/CoreELEC/common_drivers/issues/64). Implementación propia, sin incorporar fuentes de drivers ni aplicaciones externas.

**Exportar mediciones** guarda hasta 600 registros en JSONL. El medidor y Crystal son independientes. Oculta el medidor al ensayar composición. El tiempo de UI proviene de Choreographer y los contadores de vídeo de Media3. GPU, composición y calidad óptica permanecen desconocidas en la app. Para atribuir jank y verificar composición, contrasta [FrameTimeline](https://perfetto.dev/docs/data-sources/frametimeline) y una traza de la [capa de vídeo](https://source.android.com/docs/core/graphics/hwc). Las capturas negras no aportan evidencia de calidad.

Desde la raíz, con Python 3.8 o superior, lista primero las muestras del laboratorio. En el manifiesto externo usa `runId` y `sample` en cada fila en lugar de `telemetry` y `receipt`. Vincula los originales antes del análisis.

```sh
python3 -B scripts/vpp/bind.py Crystal-VPP.jsonl
python3 -B scripts/vpp/bind.py Crystal-VPP.jsonl matriz.json > serie.json
python3 -B scripts/vpp/matrix.py serie.json
python3 -B scripts/vpp/bind.py Crystal-VPP.jsonl pares.json > muestra.json
python3 -B scripts/vpp/ledger.py record muestra.json registro.jsonl
```

La [matriz 2×2](../../scripts/vpp/README.md) separa resolución y uso de GL. El [registro de no regresión](../../scripts/vpp/LEDGER.md) exige comparaciones repetidas y alineadas del mismo segmento, evidencia externa y control del detalle. Incluye valores de referencia para quince barras neutras SDR. Una medición de cadencia, una prueba sintética o la referencia HLG nunca habilitan automáticamente un perfil.

Para repetir el diagnóstico puntual en un equipo autorizado con la telemetría R3, `python3 -B scripts/vpp/reference.py --serial SERIAL` lee la capa activa y los contadores disponibles. Este diagnóstico externo requiere ADB y no forma parte de la operación de la aplicación. Si faltan marcas o contadores se devuelve N_D o null. Los campos complementarios de capa y reserva del JSON de referencia proceden de lecturas separadas.
