# Registro de no regresión para deporte SDR

El registro contrasta un perfil temporal con el modo directo durante el mismo segmento de un clip local autorizado. `ELIGIBLE` permite revisar un candidato. La herramienta funciona sin conexión, carece de acceso al reproductor y nunca activa un perfil. La homologación de la APK sigue los criterios de [SPEC-INAPP-4K](../../SPEC-INAPP-4K.md).

## Uso

Guarda la evidencia y el registro fuera del repositorio. Usa un único escritor por archivo. Ejecuta desde la raíz con Python 3.8 o posterior.

```sh
python3 -B scripts/vpp/test-ledger.py
python3 -B scripts/vpp/ledger.py record muestra.json registro.jsonl
python3 -B scripts/vpp/ledger.py status muestra.json registro.jsonl
```

Cada `record` agrega una línea con el dictamen, el motivo de parada cuando corresponda, las huellas del contexto, las muestras evaluadas y el hash de la línea anterior. El programa verifica la cadena antes de escribir. La cadena detecta alteraciones accidentales. Guarda su última huella aparte si necesitas detectar truncamientos. No es una firma.

- Salida 0, `ELIGIBLE`. Todos los pares cumplieron los criterios.
- Salida 1, `REJECTED` ante regresión o `N_D` ante evidencia incompleta. El análisis se detiene en el primer problema.
- Salida 2, `N_D` por error de lectura, JSON ilegible, consulta desactualizada o cadena dañada.

`status` comprueba de nuevo el lote. Solo devuelve el último dictamen si coinciden los datos, incluido el contexto, y el resultado recalculado. Cada cambio de firmware, pantalla, perfil, parámetros efectivos o sesión exige una medición nueva. El registro conserva alias técnicos y hashes. Excluye nombres personales, direcciones de red, credenciales y tokens del archivo de entrada.

## Lote de medidas

Usa un objeto JSON con `pairs`, un arreglo de al menos dos pares independientes. Cada par tiene una corrida `native` y una `candidate`. Alterna el orden de ejecución para controlar calentamiento. [El constructor fixture](test-ledger.py) muestra la estructura completa con datos sintéticos destinados exclusivamente a pruebas. Las dos corridas deben proceder de la misma ventana del mismo archivo. Para estudiar diferencias entre resoluciones usa [la matriz 2×2](README.md).

| Campos de cada corrida | Medida |
|---|---|
| `telemetry` | Objeto UHDVPP representativo de la ventana estable. Comprueba en toda la serie `playing`, `mode`, `effects`, `source_size`, `presented_size`, `presentation_path`, `mime`, `color`, `overlay`, `thermal` y `refreshHz`. Cada `runId` debe ser distinto. Comprueba `sourceFps`, temperatura 0 o 1, `returnUnconfirmed=false` y `stopReason=null`. Nativo usa DIRECT sin efectos. DIRECT y MQF requieren `videoSlot=DIRECT` sin actividad del filtro. El candidato usa GL con efectos, `videoSlot=EDGE` y `filterDraws` positivo o MQF sin efectos GL, con `mqf=AVAILABLE`, `frameworkActive=true` y `codecState=CONFIGURED` |
| `session`, `device`, `firmware`, `panel`, `decoder`, `captureDevice` | Alias técnicos del contexto común |
| `authorized`, `captureKind` | Material autorizado con captura óptica `PANEL_CAPTURE` o señal `HDMI_CAPTURE`. HDMI evalúa la salida previa al procesamiento del panel |
| `apkSha256`, `clipSha256`, `protocolSha256` | Hashes de la APK, el clip y el protocolo compartido de captura, medición y calibración. Usa 64 dígitos hexadecimales en minúsculas en todas las huellas |
| `traceSha256`, `captureSha256`, `maskSha256` | Huellas de traza y captura únicas por corrida, y máscara de las dos regiones compartida dentro del par |
| `hwc`, `rendererDrops`, `freezes`, `audioOk` | Composición observada de la capa de vídeo durante la ventana, delta de descartes del renderizador, congelaciones y comprobación de audio. Exige DEVICE, cero descartes, cero congelaciones y audio correcto |
| `fps`, `clockErrorNs` | 50, 59.94, 60000/1001 expresado como número o 60 fps. Frecuencia de pantalla a menos de 0,1 Hz de la fuente. Error del reloj medido en ns, positivo y como máximo 500 000 |
| `startPtsUs`, `capturePtsUs`, `frames` | PTS inicial y capturado idénticos dentro del par. Arreglo ordenado de pares `[ptsUs, presentationNs]` con PTS de fuente y tiempo real de presentación en la capa de vídeo |
| `lumaStd8`, `temporalMad`, `laplacianEnergy` | Desviación de luminancia en códigos de 8 bits de la región activa, MAD de las diferencias temporales de luminancia normalizada en la región plana y energía media del laplaciano en la región de textura. Mismos operadores, alineación y máscaras en ambas tomas |

El operador debe contrastar las huellas con los originales y asociar la capa y los PTS a la sesión. El programa procesa medidas externas y comprueba su coherencia. Carece de acceso a los bytes de captura y al panel. Una captura interna negra o una frecuencia de la interfaz nunca acreditan la ruta de vídeo.

## Reglas de comparación

1. Mantén la superficie 3840×2160. Selecciona una fuente 1920×1080 o 3840×2160 SDR sin túnel. Excluye arranques, pausas y cambios de señal.
2. Registra diez segundos de fuente de cadencia constante en el intervalo semiabierto desde `startPtsUs`. El cálculo cuenta los PTS únicos de la rejilla nominal, permite hasta dos pérdidas y exige que el candidato no pierda más que el nativo. Calcula mediana y P95 entre las primeras presentaciones de esos PTS. La mediana admite el error del reloj. El P95 admite dos periodos como máximo y no puede superar al nativo más el error. El control adicional de pausa limita el intervalo máximo a tres periodos más el error y la deriva a uno más el error.
3. En `native` calcula la varianza local de luminancia en ventanas 5×5. Anota `p35` y `p85`. Selecciona al menos 5.000 píxeles planos por debajo del primero y otros 5.000 de detalle por encima del segundo. Informa `quietPixels`, `detailPixels`, `quietMaxVariance` y `detailMinVariance`. Se descartan capturas con desviación de luminancia de un código o menos y referencias con MAD temporal dividida por 0,6745 fuera de [0,0015, 0,05].
4. En `candidate` incluye `profile`, `profileVersion`, `effectiveParamsSha256` del manifiesto de parámetros efectivos y `noiseErrorPct` en puntos porcentuales. La reducción porcentual de ruido debe superar ese error. La pérdida de energía de textura se limita al 3,5 %. Si supera el 0,01 %, el cociente entre reducción de ruido y pérdida de textura debe alcanzar 4. Si se mantiene o aumenta el detalle se omite la división. Registra como booleanos `halos`, `ghosting`, `blackCrush` y `ballRegression`. Cualquier defecto rechaza el ensayo.
5. Confirma `effectVerified` y `restoreVerified` en `candidate` solo tras verificar la intervención y la restauración de perfil, ruta, superficie, composición, audio y cadencia. Una solicitud de perfil por sí sola deja el caso en `N_D`.

## Referencia neutral para el panel

```sh
python3 -B scripts/vpp/ledger.py bars --black 0.05 --white 100
python3 -B scripts/vpp/ledger.py bars --black 0.05 --white 100 --readings lecturas.json
```

Sustituye los ejemplos por luminancias reales de negro y blanco en cd/m². La salida contiene 15 niveles neutros de rango limitado con Cb y Cr en 128, el blanco D65 de [BT.709](https://www.itu.int/rec/R-REC-BT.709) y luminancias objetivo según [BT.1886](https://www.itu.int/rec/R-REC-BT.1886). Para comparar un colorímetro, el JSON debe contener `maxCdError`, `maxXyError` y `patches`. Cada clave de `patches` es un código de la tabla de salida y cada valor contiene `Y` en cd/m², `x` e `y` de cromaticidad. Para negro solo se evalúa la luminancia. La prueba exige luminancia ascendente y tolerancias explícitas por barra. Devuelve 1 ante desviaciones y 2 ante datos incompletos. El resultado se incorpora al protocolo de laboratorio, separado del dictamen deportivo.
