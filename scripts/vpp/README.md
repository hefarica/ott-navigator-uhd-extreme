# Aislamiento de composición 2×2

El ensayo cruza resolución de **fuente** y efectos enviados a Media3. La superficie observada debe medir 3840×2160 en las cuatro celdas. Ese tamaño por sí solo no acredita reconstrucción, composición por hardware ni calidad visual.

| Celda | Fuente | Modo de laboratorio | Efectos enviados |
|---|---|---|---|
| 1 | 1920×1080 | GL | ≥1 |
| 2 | 1920×1080 | DIRECT | 0 |
| 3 | 3840×2160 | GL | ≥1 |
| 4 | 3840×2160 | DIRECT | 0 |

La ruta DIRECT exige `videoSlot=DIRECT`, sin llamadas al filtro. La ruta GL exige `videoSlot=EDGE` y `filterDraws` entero positivo en la muestra. Una llamada GL completada sin error solo acredita ejecución del shader. La composición y la imagen visible se miden aparte.

## Protocolo

1. Codifica el mismo segmento de un máster local en ambas resoluciones. Conserva códec, perfil, color, fps, cadencia de fotogramas clave y configuración de calidad. Comprueba que se usa el mismo decodificador. Mantén fijo el modo de pantalla. Usa la misma APK y el mismo dispositivo.
2. Mantén el túnel desactivado y el medidor oculto. Alterna el orden de las cuatro celdas por repetición para repartir el efecto del calentamiento. Si necesitas evaluar el medidor, repite la serie completa con el medidor visible en otro archivo.
3. Para cada repetición toma una ventana estable de cada celda en el mismo tramo del clip. Excluye arranque, cambio de pista, pausa y búsqueda. Conserva la traza externa por capa de vídeo y alinea la ventana con su reloj. Guarda los originales localmente. Omite credenciales, direcciones de proveedores e identificadores personales.
4. Forma un arreglo JSON de filas, una por ventana. [El generador de pruebas](test-matrix.py) muestra las cuatro filas con valores sintéticos. Sustituye los ejemplos por datos observados.

| Campo de la fila | Origen |
|---|---|
| `trial` | Entero compartido por las cuatro ventanas de una repetición |
| `device`, `decoder` | Alias local único del dispositivo y nombre real del decodificador |
| `masterSha256`, `clipSha256` | Hash del máster común y del archivo codificado específico de la resolución |
| `apkSha256`, `configSha256` | Hash de la APK y del manifiesto de condiciones comunes, sin los dos factores del ensayo |
| `telemetry` | Objeto JSON de la ventana UHDVPP, sin prefijo de log. El par `runId` y `sample` identifica una sola muestra |
| `trace` | Opcional. Resumen de la capa de vídeo extraído de la traza externa. Incluye `sha256` del original, `layerId` como texto, `startNs` entero y recuentos enteros `CLIENT`, `DEVICE`, `SIDEBAND`. Si no hay datos, omite el objeto completo |
| `receipt` | Opcional. Objeto de `UhdReceipt.toJson()` v4 de la misma ventana. Se contrastan superficie, ruta, APK, túnel, frecuencia y composición cuando hay observaciones |

Todos los hashes usan 64 caracteres hexadecimales en minúsculas. El analizador comprueba coherencia entre declaraciones. La extracción de los recuentos, la identidad de la capa y la verificación de los hashes de los originales corresponden al operador. Una captura negra, la etiqueta de ruta, los eventos de UI y el recibo aislado no determinan la composición HWC.

## Ejecución con Python 3.8 o posterior

```sh
python3 -B scripts/vpp/test-matrix.py
python3 -B scripts/vpp/matrix.py serie.json > resultado.json
```

El código de salida 0 indica `TESTED` para composición con trazas declaradas en todas las ventanas. El código 1 indica `N_D` por celdas o trazas ausentes. El código 2 indica datos incompatibles o mal formados. El análisis nunca otorga `PASS`.

Cada celda resume las medianas de sus ventanas. Las diferencias se calculan primero dentro de cada repetición y después se toma la mediana de esas diferencias. `glAt1080` y `glAt2160` calculan GL menos DIRECT. `resolutionGl` y `resolutionDirect` calculan 2160 menos 1080. La interacción resta el efecto de GL a 1080 del efecto de GL a 2160. Las comparaciones evitan las diagonales.

`externalClientPct` es el porcentaje de observaciones CLIENT de la capa de vídeo. `videoDropPct` divide descartados por la suma de renderizados y descartados. Sus diferencias se expresan en puntos porcentuales. `videoFps` procede del decodificador. `uiP95Ms` y `uiMissedPerSec` describen la interfaz. Los valores ausentes quedan como `null` y anulan el contraste de esa métrica. Para atribuir un cambio hay que revisar también las trazas y la variación entre repeticiones.
