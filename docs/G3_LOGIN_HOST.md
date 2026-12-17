# G3 — Host login probe (HTTP/HTTPS)

Fecha/hora: **2026-12-10**, ventana de sonda principal **19:01:22Z – 19:04:41Z**
(14:01–14:04 America/Bogota, UTC-5). Host Windows, `curl 8.16.0` (Schannel).

**Alcance:** solo la parte *host*. La autenticación dentro de la APP y la
persistencia de sesión tras reinicio quedan **INDETERMINADAS** (dependen de
G2/dispositivo).

## Credenciales y método

- Las credenciales se leyeron en tiempo de ejecución desde
  `C:\Users\HFRC\.uhd\provider.env` (fuera del repo), como variables
  `OTT_XTREAM_URL`, `OTT_XTREAM_USER`, `OTT_XTREAM_PASS`. **No se copian a este
  documento, al repo, a logs ni a la salida de los comandos.**
- Todas las peticiones fueron **seriales**: una cada vez, `Connection: close`,
  espera de 0,9–2,2 s entre pruebas, sin paralelismo. El proveedor declara
  `max_connections=1`; `active_cons` se mantuvo `"0"` en la sesión observada.
- User-Agent: `okhttp/4.12.0`. Con el UA por defecto de curl el CDN respondió
  **HTTP 461 con cuerpo vacío**; con UA de cliente IPTV/browser el login
  funcionó. Esto es un requisito operativo del CDN, no parte del contrato Xtream.
- No se conservaron cuerpos de respuesta en el repo: el login Xtream devuelve
  `username`/`password` dentro de `user_info`, así que solo se registran
  claves/tipos y conteos.

## Comandos reproducibles (placeholders)

```powershell
$env:OTT_XTREAM_URL='http://<panel-host>'       # puerto 80
$env:OTT_XTREAM_USER='<user>'
$env:OTT_XTREAM_PASS='<pass>'

# Login HTTP (UA de cliente requerido por el CDN)
curl.exe -sS -A 'okhttp/4.12.0' -H 'Connection: close' `
  "$env:OTT_XTREAM_URL/player_api.php?username=$([uri]::EscapeDataString($env:OTT_XTREAM_USER))&password=$([uri]::EscapeDataString($env:OTT_XTREAM_PASS))"

# Categorías
curl.exe -sS -A 'okhttp/4.12.0' -H 'Connection: close' `
  "$env:OTT_XTREAM_URL/player_api.php?username=$([uri]::EscapeDataString($env:OTT_XTREAM_USER))&password=$([uri]::EscapeDataString($env:OTT_XTREAM_PASS))&action=get_live_categories"

# Canales (sin y con category_id)
curl.exe -sS -A 'okhttp/4.12.0' -H 'Connection: close' `
  "$env:OTT_XTREAM_URL/player_api.php?username=$([uri]::EscapeDataString($env:OTT_XTREAM_USER))&password=$([uri]::EscapeDataString($env:OTT_XTREAM_PASS))&action=get_live_streams"

curl.exe -sS -A 'okhttp/4.12.0' -H 'Connection: close' `
  "$env:OTT_XTREAM_URL/player_api.php?username=$([uri]::EscapeDataString($env:OTT_XTREAM_USER))&password=$([uri]::EscapeDataString($env:OTT_XTREAM_PASS))&action=get_live_streams&category_id=<category_id>"

# HTTPS (puerto 25463, validación de certificado por defecto)
curl.exe -sS -A 'okhttp/4.12.0' -H 'Connection: close' `
  'https://<panel-host>:25463/player_api.php?username=<user>&password=<pass>'
```

## Resultado HTTP (puerto 80)

| Sonda | Status | Content-Type | Tamaño | Observación |
| --- | --- | --- | --- | --- |
| `player_api.php` login | **200** | `application/json` | 524 B | `auth=1`, `status="Active"` |
| `get_live_categories` | **200** | `application/json` | 58 350 B | **737** categorías |
| `get_live_streams` | **200** | `application/json` | 9 307 929 B | **26 525** canales |
| `get_live_streams&category_id=<primera>` | **200** | `application/json` | — | **35** canales; todas las filas con el `category_id` pedido |

Cabeceras del login: `content-type: application/json`,
`server: CDN PROXY SERVICE`, `connection: close`, `date` presente. Respuesta:
`user_info` + `server_info`.

`user_info` — claves y tipos:

| campo | tipo | valor/observación |
| --- | --- | --- |
| `auth` | Int | `1` |
| `status` | String | `Active` |
| `exp_date` | String | presente (no se reproduce) |
| `max_connections` | String | `"1"` |
| `active_cons` | String | `"0"` |
| `created_at` | String | presente (no se reproduce) |
| `is_trial` | String | presente |
| `allowed_output_formats` | array | `["m3u8","ts","rtmp"]` |
| `username`, `password`, `message` | String | presentes (no se reproducen) |

`server_info` — claves: `url`, `port`, `https_port`, `rtmp_port`,
`server_protocol`, `timezone`, `timestamp_now`, `time_now`, `process`
(`https_port` declarado = 25463; `rtmp_port` = 25462; timezone
`Europe/Amsterdam`; todo observado sin reproducir el host).

Forma de categorías: array de objetos con
`category_id` (String), `category_name` (String), `parent_id` (Int).

Forma del primer canal (claves/tipos observados): `num` Int, `name` String,
`stream_type` String, `stream_id` Int, `stream_icon` String,
`epg_channel_id` String, `added` String, `category_id` String,
`category_ids` **array**, `custom_sid` **null**, `tv_archive` Int,
`direct_source` String, `tv_archive_duration` Int, `is_adult` **Int**.
El panel real añade `category_ids` e `is_adult` y puede devolver
`custom_sid: null`; el fixture sintético de t24 usa el conjunto de 12 campos
con `custom_sid` String. Diferencia registrada para la capa de ingestión.

## Resultado HTTPS (puerto 25463)

**No verificable desde este host.** `curl` salió con **exit 7**
(`Failed to connect to <panel-host> port 25463 ... Could not connect to
server`) tras ~6,2–6,8 s, tanto con proxy de entorno (no hay variables de proxy
definidas) como con `--noproxy '*'`. Una conexión TCP directa a
`<panel-host>:25463` también falló. No hubo handshake TLS, por lo que la
validación de certificado **no se ejerció**; `ssl_verify_result=0` no es
evidencia de certificado válido cuando no hay conexión. No se usó `-k` ni se
desactivó la validación.

Conclusión HTTPS: **INDETERMINADA** (el puerto 25463 no es alcanzable desde esta
red/host en la ventana de la prueba).

## Credenciales inválidas

| Caso | Status observado | Content-Type | Cuerpo |
| --- | --- | --- | --- |
| usuario inexistente / clave inventada | **512** (una ejecución) y **513** (otra) | `text/html; charset=UTF-8` y `application/json` | vacío (0 B) |
| usuario real / clave incorrecta | **513** | `application/json` | vacío (0 B) |

No se observó **401** ni **500**, pero tampoco el objeto Xtream esperado
`{"user_info":{"auth":0}}`: el CDN/proveedor devuelve un 512/513 con cuerpo
vacío. Los reintentos posteriores (~19:04–19:05Z) pasaron a **timeout de
conexión** (`curl exit 28`) incluso para el login válido, por lo que no se
insistió más para no agravar un posible rate-limit/WAF del CDN. La
disponibilidad posterior del puerto 80 queda **INDETERMINADA**.

## Veredicto

**HOST_INDETERMINADA.**

Motivo:

- HTTP login, categorías, canales y filtro por `category_id` funcionaron en la
  ventana principal (200, JSON, conteos 737 / 26 525 / 35; `max_connections`
  String `"1"`; formatos `m3u8`, `ts`, `rtmp`).
- HTTPS en el puerto 25463 **no se pudo verificar** (conexión rechazada/timeout;
  sin handshake TLS, sin validación de certificado).
- El contrato de credenciales inválidas **no se cumple**: se observó 512/513 con
  cuerpo vacío, no `{"user_info":{"auth":0}}`; además el host pasó a timeout tras
  las pruebas de credenciales inválidas.

## Pendiente / INDETERMINADO

- **Autenticación en la APP:** INDETERMINADA — depende de G2/dispositivo.
- **Persistencia de sesión tras reinicio:** INDETERMINADA — depende de
  G2/dispositivo.
- **HTTPS 25463:** INDETERMINADA en este host; reintentar desde otra red/IP o
  cuando el CDN deje de bloquear, y registrar `curl -v`/`ssl_verify_result`.
- **Credenciales inválidas auth:0:** reintentar una sola vez desde una IP/red
  limpia y sin ráfaga de intentos; si el CDN mantiene 512/513, documentar la
  desviación del contrato en la capa de ingestión.
- **Diferencia de forma del canal real** (`category_ids`, `is_adult`,
  `custom_sid: null`): trasladar a la capa de compatibilidad/ingestión; no se
  cambió código en esta tarea.

Este documento no contiene host, usuario, clave ni cuerpos de respuesta; las
credenciales solo existen en el fichero externo indicado.

## Apéndice — reintento post-cooldown (2026-12-11)

Ventana: **2026-12-11 05:43:46Z – 05:44:37Z** (00:43 America/Bogota, UTC-5).
Presupuesto respetado: **4 peticiones HTTP** (login, categorías, canales,
credenciales inválidas) + **1 comprobación TCP** de HTTPS; todas seriales,
`Connection: close`, UA `okhttp/4.12.0`, ≥1,6 s entre peticiones, sin
reintentos agresivos. Credenciales leídas en memoria desde
`C:\Users\HFRC\.uhd\provider.env`; no se imprimen ni se commitean.

| # | petición (sin credenciales) | status | Content-Type | tamaño | tiempo | resultado |
| --- | --- | --- | --- | --- | --- | --- |
| 1 | `GET player_api.php` login | **200** | `application/json` | 524 B | 0,81 s | `auth=1`, `max_connections="1"`, formatos `["m3u8","ts","rtmp"]` |
| 2 | `GET player_api.php&action=get_live_categories` | **200** | `application/json` | 58 350 B | 1,04 s | **737** categorías |
| 3 | `GET player_api.php&action=get_live_streams` | **200** | `application/json` | 9 307 849 B | 33,91 s | **26 525** canales |
| 4 | `GET player_api.php` credenciales falsas | **513** | `application/json` | 0 B | — | no es `{"user_info":{"auth":0}}`; no es 401/500 |

Forma del login (solo claves/tipos): `user_info` con `auth` Int 1, `status`
String, `exp_date` String, `max_connections` String `"1"`, `active_cons` String,
`created_at` String, `is_trial` String, `allowed_output_formats` array,
`username`/`password`/`message` String; `server_info` con `url`, `port`,
`https_port`, `rtmp_port`, `server_protocol`, `timezone`, `timestamp_now`,
`time_now`, `process`. Cabeceras del login: `content-type: application/json`,
`server: CDN PROXY SERVICE`, `connection: close`.

Primer canal (claves/tipos): `num` Int, `name` String, `stream_type` String,
`stream_id` Int, `stream_icon` String, `epg_channel_id` String, `added` String,
`category_id` String, `category_ids` array, `custom_sid` null, `tv_archive` Int,
`direct_source` String, `tv_archive_duration` Int, `is_adult` Int. Se confirma
la forma real del panel ya observada en t44 (no es el conjunto de 12 campos del
fixture sintético).

HTTPS: comprobación TCP única a `<panel-host>:25463` → **CONNECT_FAILED** tras
~6 010 ms (el puerto no escucha desde este host). No se probó ningún esquema
alternativo ni se desactivó validación TLS. **HTTPS = INDETERMINADA.**

Credenciales inválidas: una única petición con usuario/clave falsos; respondió
**HTTP 513, `application/json`, cuerpo vacío (0 B)**, sin 401/500 pero **sin** el
objeto Xtream esperado `{"user_info":{"auth":0}}`. Se registra como desviación del
proveedor/CDN y no se insistió.

### Veredicto del reintento

- **HOST HTTP = PASS**: login (`auth=1`, `max_connections` String `"1"`, formatos
  `m3u8/ts/rtmp`), 737 categorías y 26 525 canales verificados con 3 peticiones
  seriales; la cuarta (credenciales inválidas) documentada arriba.
- **HTTPS = INDETERMINADA**: TCP 25463 sigue cerrado; sin handshake TLS, la
  validación de certificado no se ejerció.
- **APP login / persistencia de sesión tras reinicio = INDETERMINADA**: depende
  de G2/dispositivo.
- Desviación abierta: credenciales inválidas responden 513 vacío en vez de
  `{"user_info":{"auth":0}}`; reintentar una sola vez desde red limpia si se
  requiere para la capa de ingestión.

