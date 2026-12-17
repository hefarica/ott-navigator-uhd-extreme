# F7 · Subtítulos y referencia A/V

## Uso

Abre **CC** en el panel del reproductor o pulsa la tecla de subtítulos. En **Pista**, usa izquierda o derecha para recorrer las pistas compatibles y la opción de desactivarlas. **Desfase de texto** avanza o retrasa la presentación en pasos de 100 ms, con un límite de 5 s en cada dirección. Pulsa OK en esa fila para volver a cero. En **Estilo** puedes conservar el formato original, aplicar contorno o elegir letra grande sobre negro. El panel explica la ausencia de pistas o de una salida compatible. Los subtítulos incrustados en los píxeles de la imagen quedan fuera de este control.

En **A/V**, pulsa Menú para cambiar la referencia entre audio y vídeo. Aumentar el desfase relativo de vídeo 50 ms equivale a adelantar el audio 50 ms. El control utiliza el ajuste existente de audio PCM y respeta su intervalo de ±12.000 ms y su guardado por canal cuando el reproductor dispone de la clave de canal. Pulsa OK para guardar, Atrás para cancelar o 0 para restablecer. No introduce una cola de vídeo ni modifica la superficie.

## Implementación

- En `PlaybackController.kt`, el método añadido pertenece a `ProbeRenderersFactory`. Invoca a la implementación de Media3 y envuelve exclusivamente los renderers de texto añadidos. Conserva los métodos de audio y los adaptadores de relojes.
- `CaptionRenderer924.kt` delega en `ForwardingRenderer`. La posición ajustada alimenta la presentación del texto y su temporización. El tiempo transcurrido se entrega íntegro. La lectura del ajuste usa una variable volátil. El adelanto depende de que los datos de texto estén disponibles con suficiente anticipación.
- `CrystalTv.kt` consulta pistas con `isTrackSupported`, cambia únicamente las reglas de selección de texto mediante `TrackSelectionOverride` y aplica el estilo sobre `PlayerView.subtitleView`. La selección se ofrece para las pistas que Media3 reconoce en la fuente. La importación manual de archivos laterales queda fuera de esta función.
- `CaptionTiming924Test.kt` comprueba signo, límites, restablecimiento y equivalencia de las referencias. La prueba real requiere subtítulos seleccionables. Se debe verificar el cambio de idioma, el estilo, la respuesta a ±5 s, la continuidad de A/V y el guardado y cancelación al regresar al canal. Los subtítulos de mapa de bits pueden conservar el estilo definido en origen.

## Evidencia

`signatures.txt` y `medias.txt` registran la presencia de clases y firmas de Media3 en la 923. `result.txt` contiene las huellas del cambio generado después de AFR. Las observaciones en el dispositivo requieren medición independiente.
