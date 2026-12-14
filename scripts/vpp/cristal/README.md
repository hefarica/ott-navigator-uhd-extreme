# Cristal 45 LAB-BRAIN 9.5.6 con VPP

Esta variante conserva la interfaz que el usuario tenía en el Xiaomi. La compilación Android general de `fix/playback` tiene el mismo paquete, versión Android y certificado de depuración, pero otra interfaz y otro reproductor. **No instales el APK general de Gradle sobre esta variante.** La firma acredita al firmante. La comparación del contenido acredita qué interfaz se conserva.

## Base y alcance

El punto de partida es la copia local de la APK 9.5.6 aportada por el propietario. Esta versión incorpora cambios posteriores al código fuente de Cristal 45 publicado. La herramienta requiere esa base exacta y trabaja sobre una copia local. El repositorio no incluye la APK, las claves de firma ni los datos del usuario.

| Componente | Comprobación |
|---|---|
| Base 9.5.6 | SHA-256 `a6d71b184e3d5e003e24694ca433730e550ac0791ca7650a1342a9363dc986d0` |
| Interfaz de Cristal | `classes4.dex` contiene 468 clases de UI. Su SHA-256 se conserva en `cc8340be2b3b84b5fbabf85dbfff15314b01000ce160ca66d754cb5b12ec3108` |
| Archivos protegidos | 432 entradas idénticas, incluidos manifiesto, recursos, fuentes, iconos, catálogo, ajustes y los demás DEX. Se excluyen las firmas de la comparación de contenido |
| Código cambiado | En `classes2.dex` se modifica EasuProgram. En `classes13.dex` se modifica PlaybackController. Audit.java normaliza y compara los demás métodos y campos |
| Código añadido | `classes17.dex` contiene únicamente las clases VPP. La verificación rechaza clases de otros paquetes o definiciones duplicadas |
| Candidata verificada en el Xiaomi el 13 de diciembre de 2026 | SHA-256 `5f2686dcf57339375ca7f1d589fdba8a83e2031be379655877cf40aaa0707add`. La instalación conservó el UID y la firma. Esta huella corresponde a ese archivo firmado concreto |

## Funcionamiento

Se conservan el menú, la navegación y el laboratorio originales. En esta variante no se añade el panel de imagen del prototipo. El código consulta MQF y amvecm en modo de lectura, mide la interfaz y los contadores de vídeo por separado y usa la [referencia del canal modelo](../../../docs/vpp/referencia-4k.json). El registro local UHDVPP omite títulos, direcciones y credenciales.

La corrección utiliza las muestras espaciales del shader existente. No agrega lecturas de textura, otra pasada, otro reproductor ni una conexión de red. Requiere que la app anterior ya esté dibujando con EasuProgram, una señal de directo SDR identificada, superficie UHD, datos de temperatura válidos, al menos 2,5 segundos de búfer y tres muestras estables. La intensidad máxima es 1 hasta 576 líneas, 0,8 hasta 720 y 0,6 por encima. Conserva los límites locales y de color del filtro anterior. La orden caduca a los 1.500 ms sin renovación.

La ruta directa queda intacta. El ajuste adicional se omite en UHD, HDR, HLG, Dolby Vision, DRM, modo FIT sin corrección y cuando faltan datos. Los descartes y el déficit de cadencia suspenden el refuerzo. La app original sigue controlando la selección de ruta y su presupuesto de procesamiento. Los ensayos manuales de perfiles MQF y el selector de MP4 del prototipo permanecen fuera de esta variante. Una llamada de dibujo con ganancia no certifica la salida óptica ni la composición HWC.

## Reconstrucción privada

Requiere Java 17, Python 3.10 o superior, SDK Android 36 con build-tools 36.0.0, las herramientas de línea de comandos con dexlib2 y las dependencias Media3 1.8.1 y Kotlin 2.1.20 en la caché de Gradle. Compila primero `:app:compileBaseDebugKotlin` y `:core:uhd:classes` con el mecanismo de exclusión del repositorio. Solo se importan las clases VPP listadas en build.py. Usa un directorio privado de salida vacío.

```sh
python3 -B scripts/vpp/cristal/test-verify.py
python3 -B scripts/vpp/cristal/build.py --previous "$BASE" --out "$OUT" --sdk "$ANDROID_HOME"
python3 -B scripts/vpp/cristal/test-shader.py "$OUT/fragment.glsl" "$OUT/candidate.glsl"
```

La prueba del shader se ejecuta con Mesa EGL/GLES en Linux. En la franja sintética de 3840×16, las 20 configuraciones sin refuerzo coincidieron byte por byte con el original. Con refuerzo se redujo el error cuadrático del ruido sintético en los dos niveles evaluados. La escena real y la imagen final del panel requieren medición independiente.

Firma `aligned.apk` con la misma clave local que la base. Verifica el APK firmado y compara el SHA-256 del certificado con el original. Ejecuta la comprobación de contenido después de firmar.

```sh
apksigner verify --verbose --print-certs "$BASE"
apksigner verify --verbose --print-certs "$SIGNED"
python3 -B scripts/vpp/cristal/verify.py "$BASE" "$SIGNED"
```

Si cambia la interfaz, el paquete, la firma o la base, se descarta el candidato. Para la recuperación se conserva la APK original exacta. La instalación sobre la misma aplicación debe mantener los datos. Tras actualizar, comprueba la huella instalada, el UID y el arranque cuando el dispositivo esté libre. Comprueba UHDVPP, UHDPROGRESS y UHDRESERVE en una reproducción autorizada antes de declarar mejoras de imagen.
