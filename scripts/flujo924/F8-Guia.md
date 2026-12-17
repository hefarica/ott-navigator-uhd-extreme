# F8 · recogida local de métricas en el Xiaomi

**Estado de las mediciones** · Pendientes en dispositivo. El colector guarda un JSON de agregados por sesión. Su prueba aislada usa un sustituto de ADB y datos sintéticos.

## 1. Preparación

Desde la raíz del repositorio, con Python 3.9 o superior y Android Platform Tools en el PATH, ejecutar la prueba local.

```sh
python -I -B scripts/flujo924/test_medir_f8.py
```

En sistemas que nombran el intérprete de otra forma, sustituir `python` por `python3` o `py -3`. Los ejemplos presuponen que la versión elegida ya está instalada y el equipo ya está autorizado para ADB. No se requiere root. Ejecutar la recogida únicamente cuando el uso del Stick esté autorizado. El operador selecciona la aplicación y el canal. El script nunca instala, abre, controla, detiene ni restablece la APK. Tampoco borra logcat ni descarga archivos privados.

Consultar `adb devices` localmente. Reemplazar `SERIE` por el identificador exacto del Xiaomi autorizado. Guardarlo fuera del informe. Si aparece desconectado o sin autorizar, dejar la corrida pendiente. El nombre del archivo de salida debe ser nuevo y terminar en `.json`. La carpeta de destino debe existir. No introducir nombres de canales, credenciales ni direcciones de los proveedores.

| Grupo | Paquete exigido | Código | Nombre admitido |
|---|---|---:|---|
| A | com.hfrc.ottnavigator.cristal921 | 90521 | 921AP |
| B | com.hfrc.ottnavigator.cristal923 | 90523 | 923AP o 923AV |
| C | com.hfrc.ottnavigator.cristal924 | 90524 | 924AP |

El colector exige que `dumpsys package` y `pidof` identifiquen la versión esperada y un único proceso. Anotar por separado el SHA-256 del APK instalado si está disponible. Esta comprobación de nombre y versión deja la huella binaria sin verificar. Mantener separados los resultados de 923AV y 923AP aunque ambas usen el mismo código.

## 2. Matriz de reproducción

Usar el mismo dispositivo, panel, red, entorno térmico, modo de imagen, ajuste manual de audio y tres señales para cada versión. Verificar formato y frecuencia de la fuente con el panel de motores o una medición independiente. Mantener al menos una fuente de 50 fps en C1, una HEVC 4K en C2 y una tercera señal real en C3. No dar por verificada una resolución por el nombre del canal.

Cada fila requiere abrir manualmente el canal indicado y dejarlo reproduciendo durante toda la recogida. Ejecutar cada línea por separado. Tres corridas de 80 minutos suman cuatro horas por versión y superan los 30 minutos por canal. Repetir si se interrumpe la señal por una acción del operador o si se cambia de canal. Conservar las incidencias de reproducción espontáneas.

```sh
python -I -B scripts/flujo924/medir_f8.py --device SERIE --package com.hfrc.ottnavigator.cristal921 --case C1 --minutes 80 --out A-C1.json
python -I -B scripts/flujo924/medir_f8.py --device SERIE --package com.hfrc.ottnavigator.cristal921 --case C2 --minutes 80 --out A-C2.json
python -I -B scripts/flujo924/medir_f8.py --device SERIE --package com.hfrc.ottnavigator.cristal921 --case C3 --minutes 80 --out A-C3.json
python -I -B scripts/flujo924/medir_f8.py --device SERIE --package com.hfrc.ottnavigator.cristal923 --case C1 --minutes 80 --out B-C1.json
python -I -B scripts/flujo924/medir_f8.py --device SERIE --package com.hfrc.ottnavigator.cristal923 --case C2 --minutes 80 --out B-C2.json
python -I -B scripts/flujo924/medir_f8.py --device SERIE --package com.hfrc.ottnavigator.cristal923 --case C3 --minutes 80 --out B-C3.json
python -I -B scripts/flujo924/medir_f8.py --device SERIE --package com.hfrc.ottnavigator.cristal924 --case C1 --minutes 80 --out C-C1.json
python -I -B scripts/flujo924/medir_f8.py --device SERIE --package com.hfrc.ottnavigator.cristal924 --case C2 --minutes 80 --out C-C2.json
python -I -B scripts/flujo924/medir_f8.py --device SERIE --package com.hfrc.ottnavigator.cristal924 --case C3 --minutes 80 --out C-C3.json
```

## 3. Pruebas separadas de UX y sincronía externa

Hacer estas pruebas adicionales en cada versión que permita el recorrido con el mismo contenido. Cambiar el paquete y el prefijo de salida para A y B. El modo UI muestrea la interfaz cada segundo. Mantener el desplazamiento activo al medir los fps, pues las pausas también quedan registradas.

```sh
python -I -B scripts/flujo924/medir_f8.py --device SERIE --package com.hfrc.ottnavigator.cristal924 --case UI --minutes 3 --out C-UI.json
python -I -B scripts/flujo924/medir_f8.py --device SERIE --package com.hfrc.ottnavigator.cristal924 --case CLAP --minutes 1 --out C-CLAP.json
```

1. Durante UI, comprobar la cantidad real de canales. Desplazarse 100 posiciones o más, abrir un canal, volver y verificar posición y foco. Ejecutar un filtro, abrir la guía con caché y pulsar «Probar EPG» si está disponible. Cronometrar por separado desde la acción hasta que se vea la guía. Las métricas de consulta y de filtro miden los puntos de instrumentación de la aplicación.
2. Para CLAP, usar el mismo clip local de referencia con destello y pulso sonoro simultáneos en origen. Si una versión carece de ruta para ese clip, dejar la prueba pendiente. Comparar la luz del panel y el audio real con una captura externa sincronizada. Anotar el instrumento, su resolución temporal, su calibración y la diferencia de tiempos de salida de audio menos vídeo en ms. Un signo positivo indica sonido tardío. El colector no activa cámara ni micrófono. El campo `clap_external_ms` queda en null hasta documentar esa prueba aparte.

## 4. Interpretación y límites

El código de retorno 0 indica que terminó el tiempo programado, 1 indica interrupción o pérdida del flujo logcat y 2 indica que no se pudo crear la captura. Un resultado parcial se conserva para diagnóstico. El script comprueba el PID cada 10 s y vuelve a consultar la identidad al final. Un cambio de PID requiere una nueva corrida. Si se detiene con Ctrl+C se intenta cerrar el JSON parcial. Revisar `status`, `logcat_incomplete`, tiempo transcurrido, número de muestras y cobertura medida antes de comparar resultados. Una ausencia de muestras se representa con null. Un tiempo completo por sí solo no valida la fase.

| Métrica | Procedencia y precaución |
|---|---|
| A/V | `logcat` filtrado por PID y etiqueta `av_sync`. Se descarta la primera línea elegible de `-T 1` porque puede pertenecer a la corrida anterior. P95 y P99 se calculan por rango más próximo sobre el valor absoluto de `audio_us − video_us` en ms. Se rechazan pares repetidos, antiguos, incoherentes o en discontinuidad. `lab4_zero_manual_abs_drift_ms` restringe el conjunto a LAB 4 con ajuste manual cero. No equivale a una medición física ni a una prueba sintética de régimen estable. Distinguir `egl_latch` de presentación efectiva. |
| Pulso | Los intervalos se obtienen de `sample_ns` dentro de la misma generación. Contar los que quedan fuera de 100–200 ms y revisar `policy_unavailable`. Un hueco también puede deberse a pérdida de logs. |
| Rebuffers y descartes | `CRISTALPLAY` cuenta entradas observadas en BUFFERING después de PLAYING dentro de la misma generación y discontinuidad. Omite el llenado inicial, pausas y saltos detectados. La duración se calcula hasta volver a PLAYING. Los descartes usan diferencias no negativas de los contadores. `media3_rendered_fps` procede de fotogramas entregados por el renderizador. En versiones sin esa instrumentación faltarán datos. |
| Cadencia | `video_surfaceflinger` consulta cada segundo la segunda marca de `SurfaceFlinger --latency` para una única SurfaceView del paquete. `gt_30ms_pct` expresa el porcentaje de intervalos estrictamente mayores de 30 ms. Solo comparar con la meta ≤ 5 % en 50 fps y panel compatible si la cobertura lo permite. Si hay varias superficies, redacción del sistema o incompatibilidad, dejar pendiente. Verificar `sampled_seconds` y discontinuidades de la ventana de observación. |
| Presentación de la 924 | `player.presentation_by_clock` muestra por separado `codec_surface` (marca de renderizado de MediaCodec) y `egl_present` (EGL_DISPLAY_PRESENT_TIME_ANDROID). El contador suma únicamente diferencias entre marcas consecutivas válidas durante reproducción, sin cruzar reinicios de salida. Excluye el instante previo de envío, EGL latch, duplicados, tiempos futuros, muestras de más de 250 ms y marcas EGL sin correspondencia de vídeo. La primera lectura de cada generación establece la referencia. Los límites de 30 y 60 ms son estrictos. La cobertura en segundos, los rechazos y los fps se calculan con los intervalos observados. Si faltan datos figura null. Estos indicadores complementan SurfaceFlinger. No se suman entre relojes ni acreditan la latencia física del panel. |
| Interfaz | `ui_gfxinfo` toma `gfxinfo framestats` de una única ventana con Flags=0. Mide intervalos de IntendedVsync y coste hasta FrameCompleted. Los fps de interfaz incluyen la inactividad. La cadencia de vídeo se mide por separado. Fuera de UI se consulta la interfaz cada 10 s. Ambos conjuntos descartan la primera instantánea y evitan volver a contar las mismas marcas. |
| Sistema | Cada 30 s se consulta VmRSS del proceso o RSS de ps, convertido a bytes. Las zonas térmicas legibles de sysfs se identifican por índice. Se interpretan valores de 1000 a 180000 como miligrados Celsius. Cualquier otra unidad requiere revisión local. El máximo es el mayor valor muestreado. |
| Guía y filtro | `CRISTALEPG` publica canales, mapeados, sin mapear, programas y cobertura de 12 h como 100 × covered / (mapped + unmapped). Exigir credenciales reales, ausencia de error, datos vigentes y cobertura ≥ 80 %. El tiempo de descarga fresca se recoge con downloaded=1, stale=0 y error=0. Contrastar con < 60 s. Medir también la apertura visible de la guía con caché frente a < 2 s. `CRISTALNAV` mide `filterUiMs` frente a < 200 ms. |
| Confidencialidad | El archivo excluye serie, PID, texto de canales, URLs, correos, claves y líneas de log. Se aceptan solo las identidades y clases de eventos previstas, campos numéricos y estados conocidos. Las salidas de error de ADB quedan descartadas. |

Guardar un informe por variante y adjuntar los JSON a la copia del informe vacío. No combinar percentiles mediante promedios. Establecer el grado de comparabilidad indicando tiempos, cobertura y mediciones externas pendientes. El coste de las consultas ADB puede afectar al resultado y debe permanecer igual entre variantes.
