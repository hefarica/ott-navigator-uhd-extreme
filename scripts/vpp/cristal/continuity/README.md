# Cristal 9.5.6 · Continuidad y FPS de directo

El punto de partida es la copia de Cristal cuyo SHA-256 es `a6d71b184e3d5e003e24694ca433730e550ac0791ca7650a1342a9363dc986d0`. Conservar otra copia de solo lectura. No instalar la compilación general de la rama encima de Cristal. La compilación general integra por separado la lectura de FPS y el diagnóstico. El parche acumulado de 34 archivos para 4442ae4 contiene otros cambios de interfaz y transporte que no forman parte de esta integración.

## Preparación

Con JDK 17, Android SDK 36, las dependencias fijadas por el constructor de Cristal, el Excel de control y un directorio de salida nuevo, este comando prepara C1 desde la raíz del repositorio.

```sh
python3 -B scripts/vpp/cristal/continuity/candidate.py \
  --stage C1 --previous "$BASE" --backup "$COPIA" --workbook "$EXCEL" \
  --sdk "$ANDROID_HOME" --out "$SALIDA"
```

El resultado es aligned.apk sin firmar. El constructor no instala, no cambia la configuración del dispositivo y no incluye claves. Para comprobar una copia C1 o F6 ya firmada, repetir con el mismo directorio y añadir `--signed "$FIRMADA"`. Se exige la firma de la base y la misma carga útil. El control Preparar permite construir y deja pendiente la aceptación física. El informe registra deviceTested=false.

| Variante | Diferencia respecto de la referencia | Validación |
| --- | --- | --- |
| C1 | Recuperación condicionada a cierre del lector, un solo acceso, bloqueo de reintento por HTTP 407, aviso tras dos segundos sin avance y precarga alineada en 36 perfiles | Comparar con la base |
| F2 | Salida directa de banco para aislar composición | Comparar 720p y 2160p en ambas rutas |
| F4 | Protección ante pérdidas próximas y recuperación gradual tras 60 segundos limpios | Medir descartes, coste y temperatura |
| F6 | C1 más diagnóstico de cadencia, lectura opcional de Xtream y Media3 sin voto de ventana para el directo. Excluye las variantes gráficas | Comparar con C1 tras cerrar las fases anteriores |

## Cadencia

El control de compilación compara las 36 filas de LABcandidato con los tres JSON derivados del respaldo, los cuatro indicadores de FPSauto y la identidad de la base. La comprobación firmada exige además que el tamaño y el SHA-256 estén registrados en la fila de la variante de Continuidad. Una nueva firma exige una nueva copia del libro con la huella correspondiente. El informe vincula el APK y el Excel por SHA-256.

Media3 1.8.1 administra la solicitud sobre la superficie con ONLY_IF_SEAMLESS, su estrategia predeterminada. No se modifica la velocidad de reproducción ni se fuerza una resolución o frecuencia. La solicitud depende de Android, la superficie visible y los modos del televisor. En la ruta GL el decodificador puede entregar a una superficie intermedia. Verificar por separado la salida física.

UHDCADENCE separa los FPS opcionales del proveedor, formato de pista, cadencia observada al entregar al renderizador y Hz de Android. Los campos de catálogo son orientativos. Las muestras de PTS exigen al menos un segundo estable. Al cambiar de pista o fuente, ante descartes o huecos se vuelve a medir. Un valor N_D indica falta de evidencia. No extraer una tasa del nombre del canal. No registrar credenciales ni direcciones.

## Pruebas y retorno

Las pruebas de CI usan un servidor local, tiempos sintéticos y datos de F1. En RateTest, RefreshPlan simula las decisiones de la política histórica para comparación. El selector de modos de esa simulación no se ejecuta en F6 automático.

Para aceptar en banco, mantener fuente autorizada, resolución y filtros comparables, respetar el límite de sesiones y comprobar primero el retorno. Medir 50 → 59,94 → 50, 25, 29,97, 60 y un canal sin tasa declarada. Registrar Hz reales, tiempo al primer cuadro, pausas, reserva, descartes y P95/P99 de presentación. Verificar diez retornos de 30 segundos, tres ventanas de 10 segundos, dos horas de directo y veinte cambios. Un modo sin cambio debe quedar registrado. Un fallo de autorización exige resolver el acceso. La recuperación no sustituye esa autorización.

## Referencias

- [Android y Surface](https://developer.android.com/media/optimize/performance/frame-rate)
- [Media3 1.8.1 y VideoFrameReleaseHelper](https://github.com/androidx/media/blob/1.8.1/libraries/exoplayer/src/main/java/androidx/media3/exoplayer/video/VideoFrameReleaseHelper.java)
- [Kodi y múltiplos de la frecuencia](https://github.com/xbmc/xbmc/blob/master/xbmc/windowing/Resolution.cpp) como contraste técnico, sin incorporar código.
