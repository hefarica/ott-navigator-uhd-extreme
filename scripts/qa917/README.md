# Cristal 921 APE · Operador de imagen · 90521

**Candidata de laboratorio, pendiente de homologación.** El paquete independiente `com.hfrc.ottnavigator.cristal921` utiliza la firma de laboratorio de Voraz y 917. Conserva datos separados. Necesita su propio inicio de sesión. Cerrar el directo anterior antes de abrir otro. Mantener la referencia 90511 instalada con sus datos.

## Cómo ver el ajuste en acción

1. En Laboratorio UHD, usar TOMA 3.0 y elegir el perfil habitual. En Cristal 921 APE seleccionar **APE en vivo**. Volver a sintonizar una fuente SDR HD con contornos habilitados. La primera instalación arranca en Normal por seguridad.
2. Abrir **Diagnóstico 921**. La marca VISUAL_921_OK confirma que se cargaron los recursos. Para acreditar actividad comprobar que crecen `script_updates` y `draws`, con `effective_controls=true`, `mask` distinto de cero y P95 dentro de `limit_ns`. Un ajuste calculado puede quedar vetado por la máscara. La muestra registra el perfil, el factor, la banda, la varianza de grano y los valores de los cuatro controles. El recibo se identifica por `cristal921`.
3. Para comparar, usar el mismo material primero en Normal y luego en APE en vivo. En Normal se desactiva la medición de escenas. Volver a sintonizar después de cada selección de modo. Si se necesita volver a la aplicación anterior, cerrar esta candidata y abrir la anterior conservando su almacenamiento.
4. Si aparece FIT, WAIT_TRACK, AUTO_NORMAL, NO_GPU_BUDGET, HOT, MEMORY, GL_COMPILE_SAFE o NATIVE_OR_PROTECTED, revisar el motivo antes de dar por activo el realce. La falta de tiempo de GPU válido impide habilitarlo. El comportamiento real en el Xiaomi requiere comprobar los contadores durante la reproducción.

## Dos escalas de decisión

La señal visual se procesa en el dispositivo. El archivo `visual.py` expresa la política como una función numérica de doce entradas. El compilador `visualcompile.py` acepta un subconjunto aritmético restringido, valida el árbol sintáctico y genera `vision.bin`. El programa de 1.134 bytes se evalúa con la clase VisualScript del séptimo DEX. El APK lleva el fuente, el programa y la matriz `visual.json` sellados por SHA-256. No descarga código ni carga CPython. Cambiar las reglas exige volver a compilar y firmar. Los ajustes cambian durante el vídeo sin modificar la APK.

- Cada seis dibujos elegibles, Meter solicita una muestra. Scene calcula histograma, sombras, movimiento, varianza en zonas lisas, color, bordes, persistencia y vegetación. Vision selecciona la fila LAB y la banda de escala. Amortigua la variación incorporando el 25 % de la diferencia, salvo en cortes y cambios de condición. El operador regula limpieza, nitidez, intensidad de color y microcontraste con topes de 0,50 / 0,60 / 0,15 / 0,20. Las máscaras del shader restringen la acción a los píxeles aptos.
- **Operador de imagen → Solo local** funciona sin servicio. **Local + LLM** es voluntario y dura hasta el cierre del proceso. Requiere habilitar las consultas de calidad al LLM del asistente, URL HTTPS terminada en `/chat/completions`, modelo y clave propios. El operador delega en un hilo independiente. Envía los promedios de ocho muestras y el modo numérico al servicio configurado. Omite imágenes, canal, cuenta IPTV y URL de reproducción. El servicio recibe su propia credencial de API y puede cobrar por consulta.
- Como máximo se hace una consulta por minuto. Solo se acepta NEUTRAL, CLEAN, EDGE o NATURAL. La sugerencia puede ajustar hasta un 8 % relativo dentro de los límites, sin activar un módulo prohibido. Vence en 15 segundos como máximo o se invalida por cambio de escena. Ante fallo, demora o respuesta inválida sigue el control local. La prueba HTTPS fue simulada. La aplicación mantiene las funciones previas del asistente y Telegram.

## Inventario visual y trazabilidad

Revisión 70e3d74a690769658ee11bdf65b80b3bd305c3a2 de [IPTV Navigator PRO](https://github.com/hefarica/IPTV_Navigator_PRO_v5.4_MAX_AGGRESSION/tree/70e3d74a690769658ee11bdf65b80b3bd305c3a2). El análisis corresponde al repositorio. Se desconoce qué estaba activado en un servidor en producción. El anexo Fuentes-visuales.csv identifica 21 referencias con ruta, campo y huella. El importador verifica la revisión y registra diez fuentes directas. Las ponderaciones de adaptación son de Cristal y se pueden auditar en importVisual.py.

| Referencia | Tratamiento en origen | Resolución para Android |
|---|---|---|
| V01–03 | Crystal UHD, REA adaptativo, suavizado espacial, detalle, color y contraste | Máscaras de luminancia, rango y textura, reducción de ruido de croma, protección de luces, piel, texto y césped en el mismo pase. |
| V04–07 | PlayerHub, MetaMapper, ReaBridge y FluidBridge | Cuatro controles acotados con valores iniciales y máximos por perfil. |
| V08–09 | PRISMA de JIT y banco | Cinco bandas por raíz del cociente de áreas. Se emplean las dimensiones reales y se evita amplificar dos veces. |
| V10–12 | Intensidades UHDX, seis recetas FFmpeg y doce perfiles LAB | P0 a P5.5. Cada medio paso hereda la familia de su perfil base y conserva los coeficientes GrainX propios. Las sesenta combinaciones de perfil y banda alimentan Vision. |
| V13–14 | Canary, hqdn3d, gradfun, unsharp, geometría y grano | El banco conserva la referencia completa. Se adaptan limpieza espacial, debanding y realce limitado. No se inyecta ruido, brillo global ni una segunda transcodificación. |
| V15–18 | Contratos 4K, 6K, superresolución y REA | Proteger la geometría y el color original, excluir el 4K nativo del realce. Sin lienzo ficticio, conversión HDR o interpolación de FPS. |
| V19–20 | Pesos fijos de mezcla y límites de coste del motor Rust | Se conserva la restricción por coste local. No se cargan modelos ni se incorpora un segundo motor de reproducción. |
| V21 | Etiqueta SSR en demultiplexado | Corresponde a audio. Excluida de las decisiones de imagen. |

Las etapas temporales largas de servidor, el desentrelazado y las curvas globales de niveles quedan fuera de esta versión. La comparación de 920 incluye sus programas Mobile y Detail ejecutados en el banco. No atribuye actividad real en Android a una clase presente en ese archivo. El objetivo es poder contrastar cada adaptación con la referencia, sin importar el servidor ni modificar transporte, reconexión, reserva, sincronía o selección de pista.

## Modos disponibles

| Modo | Tratamiento |
|---|---|
| Normal | Predeterminado. Usa el programa conservado de la 90511 y mantiene la selección previa de contornos al volver desde un modo de prueba. |
| Limpieza HD | Bilateral con pesos de rango y extensión solo en áreas lisas. El césped detectado deja el programa original. |
| Deportes | Tratamiento móvil manual con límite en contraste y textura. La energía de césped mayor al 100 % también puede incluir ruido. |
| Detalle | Refuerzo manual de bordes con protección de texto y piel. Excluye RCAS. El error de logo sigue sobre la meta. |
| Máximo | Elige los módulos permitidos por el presupuesto para fuentes de hasta 30 fps. Mantiene la tasa de la fuente. |
| Auto | Requiere selección explícita. Aplica intensidad reducida bajo el suelo de bits por píxel del perfil GrainX y conserva Normal si la tasa es desconocida o suficiente. |
| APE en vivo | Usa los cuatro controles y la tabla de Máximo con restricciones adicionales. Excluye Deporte y Detalle, suprime reconstrucción sobre 30 fps y retira la limpieza en césped. |

Para desactivar el tratamiento adicional, seleccionar Normal. Si hay un fallo de reproducción, cerrar la candidata antes de volver a la referencia. Conservar ambas instalaciones y sus datos. La evaluación no abrió sesiones del proveedor ni modificó el televisor.

## Diseño y límites

- Respecto a 917 se mantienen idénticos los DEX 1–6, las bibliotecas y los recursos ajenos a imagen. El cambio ejecutable se concentra en el séptimo DEX. Respecto a 90512 se sustituyen cuatro clases del cuarto DEX mediante cambios comprobados sobre la huella exacta. LabActivity añade el selector, ContourLab informa pista y recibos, PlaybackShaderController selecciona el escalado único cuando cabe y EasuProgram invoca la alternativa con retorno al dibujo original. Los DEX 1, 2, 3, 5 y 6, los catálogos y las bibliotecas nativas permanecen idénticos a la 90512. Telegram y el modelo remoto se conservan. La política de vídeo trabaja localmente.
- KrystalProbe se define una vez en classes7.dex. Revisa el inventario de siete DEX y los sellos de los dos programas y la política. El verificador recorre todos los DEX, comprueba clases duplicadas y resuelve las llamadas de entrada. El enlace estático deja pendiente la prueba de arranque en Android.
- El nuevo tratamiento SDR trabaja en un pase. Calcula la fase por división entera y fracción de 16 bits. Separa luma y croma, limita el debanding a sombras, aplica el bilateral y autoriza reconstrucción direccional por textura. Usa Lanczos-3 para escala entera y una adaptación de EASU de doce muestras para escala fraccionaria. El croma conserva la interpolación lineal. La adaptación de RCAS y el refuerzo 916 son excluyentes. Las protecciones se integran en los pesos. Dither acotado solo en sombras con variación.
- Se evita apilar filtros. La rama de escalado único solo se aplica a la ruta adaptativa SDR elegible, sin barras y con memoria suficiente. Normal y las excepciones de geometría conservan la ruta anterior. La política de entrega al panel no cambia. HDR, HLG, Dolby Vision, DRM y 4K nativo quedan fuera del tratamiento adicional. No se añadió conversión BT.2390 local para un panel sin passthrough, inferencia Anime4K o FSRCNNX ni un segundo decodificador. La selección efectiva del códec, entrega de HDR, cero copias del vídeo, modo físico y profundidad real de cola se deben verificar en el equipo.
- Las muestras proceden del búfer GL de salida. Se solicita una miniatura de 32 × 18 cada seis dibujos aptos y se recoge mediante PBO y fence con espera cero. La CPU recibe solo 2.304 bytes por muestra. El histograma de 16 bins, varianza, bordes estáticos, croma y movimiento son aproximaciones. Los cortes de escena se detectan al recibir las muestras. No hay conservación de fotogramas completos ni analítica de escenas en Normal.
- El compilador Python puntúa de manera determinista 256 vectores de ocho bits con restricciones duras. Incluye costes lineales, interacciones, tiempo al cuadrado y distancia de Hamming al estado anterior. El desempate es lexicográfico. El bit HDR queda vetado en SDR. No usa aleatoriedad, intérprete ni servidor en reproducción.
- La LUT usa 6 modos base, 128 patrones visuales, 2 estados de escala, 2 térmicos, 3 presupuestos y 128 máscaras anteriores admisibles en SDR. La estabilidad mínima para el cambio es de 12 dibujos, salvo corte detectado y veto de protección. El modelo de costes inicial usa 432 medidas **de Mesa en CPU** y penalizaciones de diseño. No está calibrado con el Xiaomi. DeviceCosts registra P95 local por máscara en el contexto GL y puede vetarla. Faltan mediciones por módulo del stick.
- El controlador exige una ventana válida de GPU, señal en reproducción y aprobación de ContourLab. Descarta coste obsoleto, exige 12 muestras y usa hasta 48. El límite es el menor entre el heredado y el 80 % del periodo, hasta 26 ms a 30 y 13,3 ms a 60 fps. Temperatura moderada veta detalle y reconstrucción. En severa conserva la ruta base. Los estados 4 a 6 conservan FIT. Sin temporizador válido, se conserva el original. No se acredita ausencia de pantallas negras sin pruebas en Android.
- Se estima la memoria de una entrada, dos salidas y márgenes. El tope es 128 MB y se requieren al menos 250 MB disponibles. A 1080p hacia 2160p la estimación es 101.020.160 bytes. La medida real queda pendiente. El filtrado no utiliza modelos neuronales.

## Reproducción privada del banco

Se necesitan JDK 21, Python 3 con NumPy, FFmpeg con libx264 y libx265, Mesa EGL/GLES, los programas de construcción de scripts/voraz y el banco de fútbol original del propietario. Trabajar desde una carpeta nueva. Las variables CP, DX, SDKJAR, SIGNER, APKTOOL, LAB_KEY y LAB_PW_FILE se describen en scripts/voraz/README.md. AND apunta a la 90512, A a la 90511, REFERENCE917 a la 90517, JSON_JAR al JAR org.json y Q al directorio absoluto de este módulo. Se utiliza también scripts/cristal957 del proyecto base. No se distribuyen material de firma ni claves. En el directorio de pruebas, preparar la carpeta recibido/scripts con el contenido correspondiente de apk-image-benchmark.zip.

```bash
set -euo pipefail
export OPENBLAS_NUM_THREADS=1 PYTHONDONTWRITEBYTECODE=1
python3 "$Q/compile.py" "$PWD/signed"
export CANDIDATE="$PWD/signed/Cristal-921-APE-90521-Lab.apk"
bash "$Q/tests/vision.sh" "$PWD/signed/qa917" "$PWD/jvm"
python3 "$Q/tests/transitions.py" "$PWD/signed/qa917" "$PWD/jvm" escenas.json
python3 "$Q/tests/script/check.py" "$PWD/signed/qa917/vision.bin"
bash "$Q/tests/advice/verify.sh"
python3 "$Q/benchmark/inputs.py"
python3 "$Q/benchmark/check.py" 720
python3 "$Q/benchmark/check.py" 1080
python3 "$Q/benchmark/check.py" sport
python3 "$Q/gate.py" "$PWD" auto-review.json
bash "$Q/tests/verify.sh" "$PWD/signed" "$PWD" "$PWD/verification"
```

Para calcular la nota contra los mínimos de las cinco APK, ejecutar `python3 "$Q/benchmark/aggregate.py" "$PWD" /ruta/al/resultados.json resumen.json` con el resumen del benchmark 916. La prueba de módulos aplica banderas de escena conocidas, sin historial temporal, con entrada y salida al mismo tamaño. Mide el programa gráfico. No demuestra la decisión de la sonda sobre una pista de TV. Hay controles separados de bordes y gris a 1×, 1,5× y 2×.

El archivo auto.json contiene los umbrales validados por perfil y altura. Un cambio de huella de programa o tabla bloquea Auto hasta una nueva verificación. Los umbrales relativos de activación no sustituyen la meta absoluta 0,30 de grano residual.

## Qué se comprobó

- Banco HD histórico con 6.912 observaciones de imagen y 360 de fútbol. Normal coincidió con 90511 en las 1.152 comparaciones HD. Deportes obtuvo 9,2314 de imagen y 8,6184 de fútbol. La meta de 9,50 sigue abierta. Ninguna nota global se extrapola a APE en vivo. El gris uniforme pasó 45 controles de precisión.
- Banco de escalado P3 1080p50 a 2160p. Las recetas de FFmpeg, los programas de 917 y 920 y la candidata recibieron los mismos seis cuadros de análisis. Se ensayó el operador en la JVM y Mesa con 12 dibujos previos y seis medidos, presupuesto simulado de 6 ms y máscara 26 en los seis. Esa máscara habilita reducción de bandas, escalado y nitidez limitada. No equivale a activar todos los módulos. Los resultados de esta carta de estrés no son intercambiables con el banco HD.
- Para reproducir la integración, preparar el directorio de escalado con los programas extraídos y ejecutar benchmark/escala.py. Luego ejecutar benchmark/live.py desde la carpeta del banco HD pasando el directorio de referencia que contiene fuente.npy, referencia.npy y banco.py, los recursos firmados extraídos, la carpeta jvm y el JSON de escalado. Esta última prueba realimenta miniaturas de la salida. El reloj gráfico, el temporizador de GPU y la entrega de miniaturas del Xiaomi quedan sin verificar.
- La prueba tests/transitions.py comprueba dos ejecuciones de la misma transición de gris uniforme a sombra con ruido y luego verde. La máscara pasó de 0 a 27 y a 24. Aunque exista un coeficiente de limpieza, la última máscara veta su aplicación. Las pruebas del compilador compararon 61.800 salidas de coma flotante. La prueba del asesor interceptó las veinte peticiones con respuestas locales, sin contactar el servicio.

## Cierre pendiente

F1 a F9 en orden, con refresco únicamente desde F6. Usar una sola sesión y medir primero Normal durante dos horas con veinte cambios y dos cortes controlados. Registrar primer cuadro presentado, reserva exacta al volver, ingresos por segundo, reintentos, fotogramas perdidos, desfase A/V, P95, memoria, temperatura y nivel real. El retorno al alcanzar el tope de memoria admite 465 ms en el banco heredado. No se modificó esa decisión para mantener la red y reserva de la base obligatoria. No promover hasta resolverlo y cumplir todos los criterios visuales y de estabilidad.
