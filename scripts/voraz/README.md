# Cristal 90512 · Reserva ×6 para TOMA

Candidata de laboratorio separada de la 90511. El punto de partida es el árbol `a4153f2625fee6668db77e9e30d6b865df31436c` y la APK verificada por `catalog.PIN`. La rama de referencia no se modifica. La construcción necesita la APK completa de respaldo porque parte de los lectores de la entrega 90511 se integraron al empaquetar.

## Alcance

La identidad de prueba es `com.hfrc.ottnavigator.voraz90512`, código 90512, nombre de versión 9.5.7 y etiqueta **Cristal x6 QA**. Firma propia de laboratorio. La candidata tiene datos y preferencias privados. No importa sesiones, listas ni credenciales de otras aplicaciones. No se distribuyen aquí APK, datos del proveedor, llaves ni historias de reproducción.

El modo se activa en **Laboratorio UHD → TOMA 3.0 · F6 LAB PLUS** para directo. La comprobación exige que el SHA-256 del ADN activo coincida con el compilado. AUTO sigue la regla de altura de la base. Los doce perfiles se pueden fijar manualmente, incluidos P2 y las variantes intermedias. Cuando el perfil todavía es desconocido se usa provisionalmente P4, como en TomaRuntime, y se vuelve a leer la selección cada segundo. La versión original de los demás catálogos conserva su cola HLS. Las etapas de imagen, los controles, el refresco y la lógica de retorno del reproductor no reciben cambios de funcionalidad.

| Perfil | Objetivo s | Máximo s | Mínimo s | Mbps nominales | Reserva MB |
|---|---:|---:|---:|---:|---:|
| P0 | 90 | 180 | 9 | 200 | 2.250 |
| P0.5 | 120 | 240 | 12 | 89,6 | 1.344 |
| P1 | 144 | 288 | 15 | 40 | 720 |
| P1.5 | 120 | 240 | 12 | 89,6 | 1.344 |
| P2 | 144 | 288 | 15 | 37,3 | 671,4 |
| P2.5 | 120 | 240 | 12 | 112 | 1.680 |
| P3 | 162 | 324 | 17 | 18,7 | 378,675 |
| P3.5 | 120 | 240 | 12 | 112 | 1.680 |
| P4 | 180 | 360 | 19 | 4,1 | 92,25 |
| P4.5 | 120 | 240 | 12 | 112 | 1.680 |
| P5 | 102 | 204 | 11 | 1,8 | 22,95 |
| P5.5 | 120 | 240 | 12 | 112 | 1.680 |

El arranque sigue en 1.500 ms y la reanudación en 3.000 ms. Las cifras de la tabla son consignas de almacenamiento. En directo solo se puede anticipar contenido disponible. Acumularlo puede aumentar la distancia al borde del directo.

## Cómo decide cada segundo

`Wire.tick` consulta la posición y la reserva de Media3 cada 1.000 ms con reloj monotónico. Puede haber demoras en el hilo de aplicación. Se usa el intervalo real transcurrido. El contador de red registra bytes útiles leídos del transporte y el de reproducción registra bytes entregados al lector. Los aciertos de caché no se vuelven a cargar al contador de red.

`Control.sample` parte de la tasa del perfil y usa los metadatos de la pista cuando están disponibles. Tras acumular al menos dos segundos de contenido válido estima C a partir de los bytes entregados divididos por el avance de reproducción más la variación de la reserva en memoria. Suaviza esa estimación con un peso de 0,30 para la muestra nueva. El caudal de entrada G usa la diferencia de bytes de red por tiempo de pared. El cálculo descarta pausas, intervalos largos y avances incompatibles. La tasa indicada por el formato puede referirse solo al vídeo.

Con T como objetivo y B como reserva útil estimada, las unidades son segundos, megabits decimales por segundo y megabytes decimales.

- Reserva total = C × T / 8. Volumen faltante = C × máx(T − B, 0) / 8.
- Recarga = C × (1 + máx(T − B, 0) / 6). Necesidad = máx(1,25 × C, recarga, pico declarado).
- Consumo por hora = 0,45 × C GB. Si G < C, la autonomía estimada en ese instante es B / (1 − G / C), suponiendo tasas constantes.
- El plazo orienta la decisión y no limita el caudal. Los segundos guardados en TS se infieren de los bytes pendientes y C. En HLS y DASH se suman duraciones completas y contiguas de los segmentos válidos.

N5 entra al abrir o recuperar el directo con reserva insuficiente. Usa factor 6, margen 0 y el horizonte pendiente hasta T. Mantiene la variante que ya eligió el reproductor. El control no obliga a Media3 a cambiar a una variante de mayor peso. Si G cae por debajo de C se recuperan enseguida los auxiliares permitidos. Cerca del objetivo, tres muestras de suficiencia y margen permiten retirar un auxiliar. Al llenar se suspenden los auxiliares, se conserva lo descargado y vuelve el N5 ordinario de factor 3,5 y margen 0,35. Se rearma tras consumir un segundo para evitar oscilaciones. N0 a N4 mantienen sus valores. Los bloqueos transitorios esperan 12 s.

## Mapa del cambio

| Ruta | Funciones y responsabilidad |
|---|---|
| `catalog.py` | `catalog` deriva objetivos, máximos, alias, respaldo gzip, enlace de contornos y constantes del ADN sellado. Las claves originales de la escala N0–N5 se conservan. |
| `src/Control.java` | `sample`, `updateReserve`, `block`, `desired` y `parallel` calculan caudal, presión y límites por perfil. |
| `src/Wire.java` | `start`, `observe`, `tick`, `report`, `status`, `pause` y `end` acotan el trabajo a la reproducción actual. Los recibos VORAZ6 y UHDTOMA identifican perfil, generación, tiempo, tasas, reserva, motivo y concurrencia lógica. |
| `src/Media.java` | `publish`, `dash` y `Source.open` trabajan con el manifiesto aceptado y la fábrica original de Media3. Exigen una referencia ya observada y conservan origen y rangos. |
| `src/Segments.java` | `plan`, `dispatch`, `begin`, `Job.run` y `close` priorizan la lectura actual, promueven una descarga en curso y cancelan trabajo especulativo. |
| `src/Raw.java` y `src/Serial.java` | `upstreamRead`, `read` y `run` serializan el cuerpo TS existente. El primer bloque se entrega antes de crear archivos. |
| `src/Store.java` | `append`, `read` y `close` retiran páginas consumidas. Semáforo compartido de un escritor y reserva libre de 128 MiB. Ante falta de espacio se declara la limitación y se favorece la reproducción. |
| `hooks.py` | `hook` y `edit` sustituyen solo instrucciones ancladas en 13 clases de la base, incluidas las rutas TS, HLS y DASH. |
| `build.py`, `tooling/` | `Headers` toma las firmas de la APK. `Merge` sustituye las clases afectadas. `Links` comprueba llamadas y campos. `build` alinea, firma y verifica los seis DEX y los ocho cambios de contenido. |
| `audit.py` y `pruebas/` | Auditoría estructural, pruebas deterministas de transporte, ciclos de disco y fuente TCP local. |

### Restricciones operativas

Una sesión de reproducción. TS conserva un único lector. HLS y DASH admiten hasta tres auxiliares además del recurso actual, sujetos al límite original del proveedor. Si solo se permite una solicitud no se crean auxiliares. Se omiten segmentos cifrados o sin coincidencia segura, cambios de discontinuidad, orígenes distintos, anuncios ambiguos y periodos no disponibles. No se recargan listas para esta cola. HTTP 403 o 429 suspende los auxiliares de esa reproducción y mantiene la vía conservadora. Los lectores lógicos no certifican el número de sockets TCP físicos.

La memoria del reproductor conserva su límite de bytes. La caché pertenece a la instalación y se retira al consumir, cambiar o cerrar. P0 puede requerir 2.250 MB además del margen de disco. Las pruebas con datos sintéticos no califican el almacenamiento, el recolector de memoria, la red ni la presentación del Xiaomi.

## Construcción aislada

Desde `scripts/voraz` con JDK 21 y Python 3, use rutas absolutas. El directorio de salida debe ser nuevo y estar fuera del árbol público. No se necesita ninguna conexión al dispositivo.

| Variable | Entrada local |
|---|---|
| `AND` | APK de referencia exacta que valida `catalog.PIN` |
| `CP` | Classpath de baksmali, smali 2.5.2, dexlib2 y dependencias |
| `DX` | Clases de dx compiladas desde `aosp-mirror/platform_dalvik` en `838bd34deecb3715b2b4006edede2ab79e42e336`, carpeta dx/src |
| `SDKJAR` | android.jar de API 34 |
| `SIGNER`, `APKTOOL` | Classpath de ApkSignerTool y archivo JAR de apktool 2.11.1 |
| `LAB_KEY`, `LAB_PW_FILE` | Almacén PKCS12 exclusivo de laboratorio y archivo privado de su contraseña |
| `OUT` | Ruta de salida nueva |

```bash
python3 -Bu build.py "$OUT"
bash pruebas/test.sh "$OUT"
```

Para repetir la prueba completa de almacenamiento se necesitan al menos 2,5 GB libres. Los ficheros de cada perfil se eliminan antes de probar el siguiente. El ensayo TCP usa exclusivamente la interfaz de bucle local, sin proveedor.

## Criterio de entrega

El banco comprueba el algoritmo y la integridad binaria. El pase a producción exige evidencia independiente en Android, continuidad de imagen y audio en el dispositivo y confirmación de los permisos del proveedor. Esta rama no autoriza una actualización de la 90511. La copia original es el control de estabilidad.
