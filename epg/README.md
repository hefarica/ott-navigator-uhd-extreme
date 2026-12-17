# Diagnóstico XMLTV para Cristal 924

Con una lista M3U del mismo proveedor y el enlace XMLTV, abrí una terminal privada desde el directorio que contiene la carpeta `epg`. Usá un archivo de base de datos dedicado a esta prueba, ya que una importación válida reemplaza su guía anterior.

```sh
python3 epg/epg_adapter.py fetch --ask-url --db x.db --m3u lista.m3u
```

Pegá el enlace XMLTV completo en la entrada oculta. Si la terminal no permite ocultarlo, el programa devuelve `private_terminal_required`. La URL posicional sigue disponible por compatibilidad y puede quedar expuesta en el historial o la lista de procesos. No se siguen redirecciones. La descarga admite HTTP o HTTPS según el enlace introducido. Utilizá HTTPS cuando el proveedor lo ofrezca.

Para analizar un archivo local sin descargar nada, ejecutá el comando siguiente.

```sh
python3 epg/epg_adapter.py analyze proveedor.xml.gz --m3u lista.m3u
```

## Interpretación

Compartí únicamente la línea JSON impresa por el programa. Conservá en privado el archivo M3U, el enlace y la base de datos de la guía.

| Campo | Interpretación |
|---|---|
| `total` | Cantidad de entradas de directo distintas de la lista. Cuando la dirección sigue el patrón de Xtream se identifica por servidor e identificador numérico. En otras direcciones se deduplican las entradas idénticas. Se excluyen rutas explícitas de películas y series. |
| `mapped`, `unmapped` | Canales asociados a un identificador XMLTV y canales sin asociación. El orden de búsqueda es `epg_channel_id`, `tvg-id` y nombre normalizado inequívoco. |
| `covered_12h` | Canales distintos con al menos un programa que se cruza con las próximas 12 horas. Incluye los eventos ya empezados que siguen al aire. |
| `coverage_pct`, `meets_80_pct` | Porcentaje de cobertura sobre `total` y comparación exacta con 80 %. Sin lista o con cero entradas, el resultado es nulo. |
| `window_start_utc_s`, `window_end_utc_s` | Extremos de la ventana en segundos Unix. |
| `wire_bytes`, `bytes` | Tamaño recibido y tamaño tras descomprimir. Cada uno admite hasta 256 MiB. |
| `programmes_bad_time`, `purged` | Filas rechazadas por fechas inválidas y eventos terminados hace tres días o más. |
| `fetch_ms` | Tiempo de la operación de red, lectura, base de datos y cálculo. Un valor del PC solo describe esa ejecución. |
| `error` | Código del error. En caso de 401 revisá el acceso, ante 404 comprobá el enlace y ante un tiempo agotado verificá la conectividad. |

La medida usa la lista local que facilitó el operador. Si su contenido difiere del catálogo autenticado en el Xiaomi, ambos denominadores pueden variar. El script no se conecta al dispositivo.

## Evidencia local

`pruebas.txt` recoge 15 pruebas sintéticas y las huellas del original y la adaptación. El transporte de las pruebas está simulado. La prueba de carga en Linux escrita en `presion_local.py` generó 200 MiB de XML y 28.000 canales en archivos temporales. Los 28.000 tenían identificador coincidente y exactamente 14.000 tenían programación en la ventana. El resultado del 50 % se esperaba por construcción. `presion_local.txt` contiene las cifras del proceso Python. Quedan pendientes las mediciones de Streamcoach y del Xiaomi.

```sh
python3 -B epg/test_epg_adapter.py
python3 -B epg/presion_local.py
```
